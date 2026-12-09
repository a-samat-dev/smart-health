#!/usr/bin/env bash
# Runs the whole Smart Health stack from source on this machine: PostgreSQL, RabbitMQ and RustFS in Docker
# (infra/docker-compose.yml), every service natively, so nothing is built into an image.
#
#   scripts/run-local.sh start     # starts what is not running yet, in dependency order, and waits for each
#   scripts/run-local.sh stop      # stops the services; the Docker infrastructure and its data stay
#   scripts/run-local.sh status    # which services are up
#   scripts/run-local.sh logs NAME # follows one service's log, such as logs sh-user-service
#
# Logs and process ids are in .local-run/. Needs Java 21, Maven, uv, Node.js and Docker. Optional settings, such
# as ADMIN_EMAILS, come from the shell or a .env file in the repository root; the Python services read their own
# .env (OPENAI_API_KEY and friends). Do not run it next to the root docker-compose.yml: they use the same ports.

set -euo pipefail

ROOT="$(cd "$(dirname "$0")/.." && pwd)"
RUN_DIR="$ROOT/.local-run"
LOG_DIR="$RUN_DIR/logs"
PID_DIR="$RUN_DIR/pids"
START_TIMEOUT_SECONDS=240

# name:port:kind, in start order; a blank line ends a group that must be up before the next starts. Port 0 has
# no HTTP port to wait for.
SERVICES="
sh-notification-service:8087:java
sh-user-service:8081:java

sh-doctor-service:8082:java
sh-clinic-service:8086:java
sh-appointment-service:8083:java
sh-feedback-service:8084:java

sh-medical-record-analyzer:0:python
sh-document-analyzer:8088:python
sh-dummy-appointment-recommender:8089:python
sh-chatbot-service:8091:python

sh-api-gateway:8080:java
"

#sh-medical-record-service:8085:java


log() { printf '%s %s\n' "$(date +%H:%M:%S)" "$*"; }
die() { log "ERROR: $*" >&2; exit 1; }

pid_of() { cat "$PID_DIR/$1.pid" 2>/dev/null || true; }

is_running() {
    local pid
    pid="$(pid_of "$1")"
    [[ -n "$pid" ]] && kill -0 "$pid" 2>/dev/null
}

port_open() { nc -z localhost "$1" >/dev/null 2>&1; }

check_tools() {
    local tool
    for tool in docker mvn uv npm nc openssl; do
        command -v "$tool" >/dev/null || die "$tool is not installed"
    done
    JAVA_HOME="$(/usr/libexec/java_home -v 21 2>/dev/null)" || die "Java 21 is not installed"
    export JAVA_HOME
}

load_root_env() {
    if [[ -f "$ROOT/.env" ]]; then
        set -a
        # shellcheck disable=SC1091
        . "$ROOT/.env"
        set +a
    fi
}

start_infra() {
    log "Starting PostgreSQL, RabbitMQ and RustFS in Docker"
    docker compose -f "$ROOT/infra/docker-compose.yml" up -d --wait >/dev/null \
        || die "the Docker infrastructure did not start; see: docker compose -f infra/docker-compose.yml logs"
}

# A stable signing key, so access tokens stay valid when sh-user-service restarts.
jwt_key() {
    local key="$RUN_DIR/jwt-private.pem"
    if [[ ! -f "$key" ]]; then
        openssl genpkey -algorithm RSA -pkeyopt rsa_keygen_bits:2048 -out "$key" 2>/dev/null
    fi
    echo "$key"
}

start_service() {
    local name="$1" port="$2" kind="$3" dir="$ROOT/$1"
    if is_running "$name"; then
        log "$name is already running"
        return
    fi
    if [[ "$port" != 0 ]] && port_open "$port"; then
        local holder
        holder="$(lsof -nP -iTCP:"$port" -sTCP:LISTEN 2>/dev/null | awk 'NR == 2 {print $1 " (pid " $2 ")"}')"
        die "port $port, for $name, is taken by ${holder:-another process}; stop it, or the root docker-compose.yml stack"
    fi
    local log_file="$LOG_DIR/$name.log"
    : >"$log_file"
    log "Starting $name"
    # Each service gets its own process group (set -m), so stop ends Maven and the JVM it forks together.
    set -m
    case "$kind" in
        java)
            (cd "$dir" && exec env JWT_PRIVATE_KEY_LOCATION="file:$(jwt_key)" mvn -q spring-boot:run) \
                >>"$log_file" 2>&1 &
            ;;
        python)
            local env_file=()
            [[ -f "$dir/.env" ]] && env_file=(--env-file .env)
            (cd "$dir" && exec uv run ${env_file[@]+"${env_file[@]}"} "$name") >>"$log_file" 2>&1 &
            ;;
        node)
            [[ -d "$dir/node_modules" ]] || (cd "$dir" && npm install --silent) >>"$log_file" 2>&1
            (cd "$dir" && exec npm run dev -- --strictPort) >>"$log_file" 2>&1 &
            ;;
    esac
    echo $! >"$PID_DIR/$name.pid"
    set +m
}

wait_for() {
    local name="$1" port="$2" waited=0
    while ((waited < START_TIMEOUT_SECONDS)); do
        if ! is_running "$name"; then
            tail -n 30 "$LOG_DIR/$name.log" >&2
            die "$name stopped while starting; its log is $LOG_DIR/$name.log"
        fi
        if [[ "$port" == 0 ]] || port_open "$port"; then
            if [[ "$port" == 0 ]]; then log "$name is up"; else log "$name is up on port $port"; fi
            return
        fi
        sleep 2
        waited=$((waited + 2))
    done
    die "$name did not open port $port within ${START_TIMEOUT_SECONDS}s; its log is $LOG_DIR/$name.log"
}

# Starts one group, then waits until all of it is up.
start_group() {
    local entry name port kind
    for entry in "$@"; do
        IFS=: read -r name port kind <<<"$entry"
        start_service "$name" "$port" "$kind"
    done
    for entry in "$@"; do
        IFS=: read -r name port kind <<<"$entry"
        wait_for "$name" "$port"
    done
}

start() {
    check_tools
    load_root_env
    mkdir -p "$LOG_DIR" "$PID_DIR"
    start_infra
    local group=() line
    while IFS= read -r line; do
        if [[ -z "$line" ]]; then
            ((${#group[@]})) && start_group "${group[@]}"
            group=()
        else
            group+=("$line")
        fi
    done <<<"$SERVICES"
    ((${#group[@]})) && start_group "${group[@]}"
    log "Everything is up: web app http://localhost:5173, gateway http://localhost:8080/swagger-ui.html"
    log "Logs: $LOG_DIR. Stop with: scripts/run-local.sh stop"
}

stop() {
    local entry name pid
    # In reverse order, so nothing calls a service that is already gone.
    for entry in $(echo "$SERVICES" | grep . | tail -r); do
        name="${entry%%:*}"
        pid="$(pid_of "$name")"
        if is_running "$name"; then
            log "Stopping $name"
            kill -TERM -- "-$pid" 2>/dev/null || kill -TERM "$pid" 2>/dev/null || true
        fi
        rm -f "$PID_DIR/$name.pid"
    done
    log "Stopped. The Docker infrastructure keeps running: docker compose -f infra/docker-compose.yml down"
}

status() {
    local entry name port kind state
    for entry in $(echo "$SERVICES" | grep .); do
        IFS=: read -r name port kind <<<"$entry"
        if ! is_running "$name"; then
            state="stopped"
        elif [[ "$port" == 0 ]] || port_open "$port"; then
            state="up"
        else
            state="starting"
        fi
        printf '%-34s %-6s %s\n' "$name" "${port/#0/-}" "$state"
    done
}

case "${1:-}" in
    start) start ;;
    stop) stop ;;
    status) status ;;
    logs)
        [[ -n "${2:-}" ]] || die "name a service, such as: scripts/run-local.sh logs sh-user-service"
        tail -n 100 -f "$LOG_DIR/$2.log"
        ;;
    *)
        echo "Usage: scripts/run-local.sh start|stop|status|logs NAME" >&2
        exit 2
        ;;
esac
