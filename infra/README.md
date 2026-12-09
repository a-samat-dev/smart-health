# Infrastructure

Local infrastructure:

```bash
docker compose -f infra/docker-compose.yml up -d
```

## Kubernetes

`k8s/` deploys the API gateway, all seven Java backend services, the Python
medical record analyzer, document analyzer, dummy appointment recommender and chatbot service, the web app, PostgreSQL, RabbitMQ, and RustFS in the
`smart-health` namespace. The mobile app is distributed separately.

Only these Services are public:

| Service | Public port |
| --- | --- |
| sh-web-app | 8090 (HTTP) |
| api-gateway | 8080 (HTTP) |
| postgres | 5432 |
| rabbitmq | 5672 (AMQP), 15672 (management UI) |

All backend HTTP Services and RustFS use ClusterIP. The medical record analyzer
consumes RabbitMQ messages and needs no Service. The dummy appointment recommender reads
and writes sh-appointment-service's tables directly (a temporary shortcut) and publishes to RabbitMQ; its Service lets
the gateway route `POST /dummy-appointment-recommender/api/v1/runs`, which runs its job by hand. The document analyzer is called
over HTTP by sh-medical-record-service at `DOCUMENT_ANALYZER_URL`. The gateway routes `/chatbot-service/**` to the chatbot service at
`CHATBOT_SERVICE_URL`. PostgreSQL, RabbitMQ, and RustFS each have one
replica, a persistent volume, and recreate updates. The cluster needs a
LoadBalancer implementation and a default StorageClass.

Run commands from the repository root.

## Continuous deployment

The cluster runs in OrbStack on `macserver` (Apple Silicon, so images are
`linux/arm64`). It is not reachable from GitHub; Argo CD inside the cluster
pulls from Git instead.

1. A push to `main` that changes a service starts `.github/workflows/deploy.yml`.
   It tests only the changed services, builds their images, and pushes them to
   `ghcr.io/a-samat-dev/<service>:<commit-sha>`.
2. The workflow then commits the new tags to `infra/k8s/kustomization.yaml`
   (`chore(deploy): release <sha>`).
3. Argo CD polls `main` every few minutes and applies `infra/k8s`. It prunes
   resources removed from Git and reverts manual changes to managed resources.

To roll back, revert the `chore(deploy)` commit. To redeploy everything, run the
workflow manually from the Actions tab.

Because Argo CD reverts drift, change Deployments, Services, and the ConfigMap
in Git, not with `kubectl edit`, `kubectl set`, or `kubectl apply`. Secrets
created by hand below are not in Git and Argo CD leaves them alone.

### One-time cluster setup

Run these on `macserver` (`ssh macserver`) from a checkout of this repository.

1. Install Argo CD (already done with v3.6.2):

   ```bash
   kubectl create namespace argocd
   kubectl apply -n argocd --server-side --force-conflicts \
     -f https://raw.githubusercontent.com/argoproj/argo-cd/v3.6.2/manifests/install.yaml
   ```

2. Give Argo CD read access to this private repository with a deploy key
   (already done; the GitHub key is `argocd-macserver (read-only)`). Add the
   public key in GitHub under Settings → Deploy keys, read-only:

   ```bash
   ssh-keygen -t ed25519 -N '' -C argocd-smart-health -f ~/.ssh/argocd-smart-health
   kubectl -n argocd create secret generic repo-smart-health \
     --from-literal=type=git \
     --from-literal=url=git@github.com:a-samat-dev/smart-health.git \
     --from-file=sshPrivateKey=$HOME/.ssh/argocd-smart-health
   kubectl -n argocd label secret repo-smart-health \
     argocd.argoproj.io/secret-type=repository
   ```

3. Create the namespace, the application Secret, and the JWT key as described in
   steps 2 and 3 of [Configure and deploy](#configure-and-deploy).

4. Let the cluster pull private images from GHCR. Create a classic personal
   access token with only the `read:packages` scope, then:

   ```bash
   kubectl -n smart-health create secret docker-registry ghcr-pull \
     --docker-server=ghcr.io --docker-username=a-samat-dev \
     --docker-password=<token>
   ```

5. Run **Build and deploy** once from the Actions tab so every image exists and
   its tag is pinned in `kustomization.yaml`.

6. Register the application. Argo CD deploys `infra/k8s` and keeps it in sync:

   ```bash
   kubectl apply -f infra/argocd/smart-health.yaml
   ```

Open the Argo CD UI through an SSH tunnel at `https://localhost:8443` (user
`admin`):

```bash
ssh -L 8443:localhost:8443 macserver \
  'kubectl -n argocd port-forward svc/argocd-server 8443:443'
```

```bash
ssh macserver 'kubectl -n argocd get secret argocd-initial-admin-secret \
  -o jsonpath="{.data.password}" | base64 -d'
```

Change the admin password after the first login, then delete
`argocd-initial-admin-secret`.

The web app is served at `https://samat-dev.space/smart-health/`. In the
Cloudflare tunnel, add a public hostname for `samat-dev.space` with path
`^/smart-health` and service `http://192.168.139.2:8090`, and place it above the
rule that sends the rest of `samat-dev.space` to the main site. Its nginx serves
the built app under `/smart-health/` and forwards
`/smart-health/<service>-service/...` requests to `api-gateway` inside the
cluster, so the browser talks to one origin and the gateway needs no CORS entry
for it. Build the image with other `BASE_PATH` and `VITE_API_URL` arguments to
serve it under another path.

The mobile app calls the gateway directly. To expose the gateway publicly, add a
public hostname to the tunnel that points to `http://192.168.139.2:8080`, then
set `GATEWAY_URL` in `infra/k8s/configmap.yaml` to that address.

### Build images manually

The workflow builds images; manual builds are for testing. Build for the
cluster's architecture:

```bash
docker buildx build --platform linux/arm64 \
  -t ghcr.io/a-samat-dev/sh-user-service:dev --push ./sh-user-service
```

Each service has its own manifest in `infra/k8s/services/`. All Deployments use
the `ghcr-pull` image pull secret.

### Configure and deploy

1. Edit `infra/k8s/configmap.yaml`: set `GATEWAY_URL` to the gateway's public URL,
   `CORS_ALLOWED_ORIGINS` to your frontend origin, and `ADMIN_EMAILS` as needed.
   The service URLs already point to their internal Kubernetes names.

2. Copy the Secret template and replace all password and API key placeholders.
   `secrets.yaml` is ignored by Git. Use distinct strong passwords and a valid
   `OPENAI_API_KEY` for record and document analysis.

   ```bash
   cp infra/k8s/secrets.yaml.example infra/k8s/secrets.yaml
   # Edit infra/k8s/secrets.yaml before continuing.
   kubectl apply -f infra/k8s/namespace.yaml
   kubectl apply -f infra/k8s/secrets.yaml
   ```

3. Generate a persistent RSA signing key and store it in a Secret. Run generation
   only for initial setup; keep the existing key on subsequent deployments.

   ```bash
   openssl genpkey -algorithm RSA -pkeyopt rsa_keygen_bits:2048 \
     -out infra/k8s/jwt-private.pem
   kubectl -n smart-health create secret generic jwt-signing-key \
     --from-file=private.pem=infra/k8s/jwt-private.pem
   ```

   PEM files are ignored by Git. The user service mounts the key read-only.

4. On a cluster without Argo CD, apply the manifests and check readiness:

   ```bash
   kubectl apply -k infra/k8s
   kubectl -n smart-health wait --for=condition=Available deployment --all --timeout=300s
   kubectl -n smart-health get pods,services
   ```

   If the public gateway address was assigned during this step, update
   `GATEWAY_URL` and reapply/restart as shown below. The Java services publish this
   URL in their OpenAPI documents.

Start the analyzer and notification service before saving records so they declare
RabbitMQ queues. The worker requires a valid OpenAI API key to process analyses.

### Optional push notifications

The notification service runs without Firebase credentials, but cannot send pushes.
To enable them, create the optional Secret from your Firebase service account JSON:

```bash
kubectl -n smart-health create secret generic firebase-credentials \
  --from-file=credentials.json=/path/to/firebase-service-account.json
```

The Secret volume is already declared. Add
`FIREBASE_CREDENTIALS_PATH=/run/secrets/firebase/credentials.json` to the
notification container's `env` in
`infra/k8s/services/sh-notification-service.yaml` and push it; Argo CD would
revert a `kubectl set env` change.

### Connections and updates

External clients use PostgreSQL's external address on port 5432 and the Secret's
`DB_USERNAME` / `DB_PASSWORD`. RabbitMQ uses its external address on port 5672 and
`RABBITMQ_USERNAME` / `RABBITMQ_PASSWORD`; its management UI is at
`http://<rabbitmq-external-address>:15672`.

These simple endpoints use HTTP/plain TCP without TLS. To limit database or broker
access, set `spec.loadBalancerSourceRanges` on their Services to your clients' CIDRs.

After a ConfigMap or Secret change, restart the deployments to reload environment
variables. Push ConfigMap changes to `main` first and wait for Argo CD to sync:

```bash
kubectl -n smart-health rollout restart deployment
```

PostgreSQL and RabbitMQ credentials initialize their persistent data on first start.
Changing the Secret later does not rotate credentials stored in existing volumes;
update those credentials in PostgreSQL/RabbitMQ as well.

Preview the manifests without changing the cluster:

```bash
kubectl kustomize infra/k8s
```

## Monitoring

`monitoring/` runs a cluster-wide logging and metrics stack in the `monitoring`
namespace, deployed by its own Argo CD Application (`argocd/monitoring.yaml`).
It covers every namespace on the cluster, not only `smart-health`.

| Component | Role | Reached at |
| --- | --- | --- |
| Filebeat (DaemonSet) | Reads every container's log on the node | — |
| Elasticsearch | Stores logs in the `logs-k8s-default` data stream for 7 days | inside the cluster, port 9200 |
| Kibana | Searches logs; data view "Kubernetes logs" | `https://samat-dev.space/smart-health/kibana` |
| Prometheus | Scrapes metrics every 30 s, keeps 15 days | inside the cluster, port 9090 |
| Grafana | Dashboards over Prometheus and the logs | `https://samat-dev.space/smart-health/grafana` |

The Java services log JSON in Elastic Common Schema (`LOGGING_STRUCTURED_FORMAT_CONSOLE: ecs`
in the ConfigMap), so fields such as `log.level`, `service.name` and `trace.id` are
searchable. Other containers' lines are kept as plain `message` text. Every line
also gets `kubernetes.namespace`, `kubernetes.pod.name` and the pod's labels.
Filebeat also splits the web app's nginx access lines into `http.response.status_code`,
`http.request.method`, `url.original` and `user_agent.original`.

Kibana's "Smart Health logs" dashboard shows the `smart-health` namespace: log volume,
warnings and errors by service and logger, web app requests by status code and path,
and the latest warning and error lines. Kubernetes probes are left out of the request panels.
The setup Job imports it from `monitoring/config/kibana-dashboards.ndjson` on every sync,
replacing changes made in Kibana. To keep a change, edit the dashboard in Kibana, export it
with its saved search (Stack Management → Saved objects → Export, with related objects),
remove the `index-pattern` line, and commit it as that file.

Prometheus scrapes any pod, in any namespace, with these annotations, and reads
container CPU and memory from the kubelet:

```yaml
prometheus.io/scrape: "true"
prometheus.io/port: "8081"
prometheus.io/path: /actuator/prometheus
```

The Java services expose `/actuator/prometheus` on their own port. The gateway
refuses `/<service>/actuator/**`, so metrics are not reachable from outside.
Grafana provisions both data sources and two dashboards:

- **Smart Health services**: the Java services' requests, errors, latency, JVM
  heap, and every container's CPU and memory.
- **Smart Health infrastructure**: PostgreSQL (connections, transactions, cache
  hit ratio, deadlocks, locks, database size), RabbitMQ (messages per queue,
  dead-lettered messages, rates, consumers, memory), the CPU and memory of
  PostgreSQL, RabbitMQ and RustFS, and the node's disk use.

PostgreSQL statistics come from `postgres-exporter` (`k8s/postgres-exporter.yaml`),
a separate Deployment that connects with the application's database user.
RabbitMQ's built-in Prometheus plugin (port 15692) and the kubelet's volume
statistics are scraped by their own Prometheus jobs, so neither the database nor
the broker restarts to be monitored. RustFS serves no Prometheus metrics, so only
its container CPU and memory are shown.

Grafana and Kibana have ClusterIP Services only. The web app's nginx forwards
`/smart-health/grafana/` and `/smart-health/kibana/` to them, so they share the
web app's `/smart-health` tunnel route and need no route of their own. nginx looks
their addresses up per request, so the web app also runs while monitoring is not deployed.

### Monitoring setup

1. Create the passwords once. Copy the template, replace every value, and apply it.
   `secrets.yaml` is ignored by Git:

   ```bash
   cp infra/monitoring/secrets.yaml.example infra/monitoring/secrets.yaml
   # Edit infra/monitoring/secrets.yaml before continuing.
   ssh macserver 'kubectl apply -f -' < infra/monitoring/namespace.yaml
   ssh macserver 'kubectl apply -f -' < infra/monitoring/secrets.yaml
   ```

   `ELASTIC_PASSWORD` and `GRAFANA_ADMIN_PASSWORD` are stored on the first start
   only. Change them later in Elasticsearch and Grafana, not in the Secret.

2. Register the Application:

   ```bash
   ssh macserver 'kubectl apply -f -' < infra/argocd/monitoring.yaml
   ```

   On every sync, the `elasticsearch-setup` Job sets the `kibana_system` password,
   the `logs-k8s` index template (7-day retention), and Kibana's data view.

Sign in to Kibana as `elastic` with `ELASTIC_PASSWORD`, and to Grafana as `admin`
with `GRAFANA_ADMIN_PASSWORD`.

### Alerts

`monitoring/config/grafana-alerts.yaml` provisions two Grafana alert rules in the
"Smart Health" folder. Each fires separately for every service (`namespace` and
`app` labels) whose share of HTTP requests answered with 5xx, over 5 minutes and
ignoring `/actuator` calls, is above the threshold:

| Rule | Threshold | For | Severity |
| --- | --- | --- | --- |
| Service error rate above 5% | 5% | 5 min | warning |
| Service error rate above 25% | 25% | 2 min | critical |

A service needs some traffic, about 3 requests in 5 minutes, before it can fire,
and no traffic counts as healthy. Both rules notify the `Samat` email contact
point, which is managed in Grafana under Alerting → Contact points; keep that
name, because the rules refer to it.

Grafana sends email through the SMTP server in the optional `SMTP_HOST`,
`SMTP_USER`, `SMTP_PASSWORD` and `SMTP_FROM_ADDRESS` keys of `monitoring-secrets`.
After adding or changing them, restart Grafana:

```bash
ssh macserver 'kubectl -n monitoring rollout restart deployment/grafana'
```

Use **Test** on the contact point in Grafana to send a test email.

The stack requests about 3.3 GB of memory, most of it for Elasticsearch (2 GB)
and Kibana (768 MB).
