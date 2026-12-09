"""Settings, read from environment variables, with defaults for a local setup (infra/docker-compose.yml)."""

import os
from dataclasses import dataclass

from psycopg.conninfo import make_conninfo

# This service's own schema: conversations, their messages and the agent's memory (LangGraph's checkpoints).
SCHEMA = "chatbot_service"


@dataclass(frozen=True)
class Settings:
    db_host: str = "localhost"
    db_port: int = 5439
    db_name: str = "smart_health"
    db_username: str = "postgres"
    db_password: str = "postgres"
    db_pool_size: int = 5
    # The services the tools read from, as the signed-in user, inside the cluster.
    user_service_url: str = "http://localhost:8081"
    appointment_service_url: str = "http://localhost:8083"
    medical_record_service_url: str = "http://localhost:8085"
    service_timeout_seconds: float = 10
    openai_api_key: str = ""
    openai_model: str = "gpt-4.1-mini"
    openai_timeout_seconds: float = 60
    # A question longer than this is refused, so one message cannot fill the model's context.
    max_message_length: int = 2000
    host: str = "0.0.0.0"
    port: int = 8091
    log_level: str = "INFO"

    @property
    def db_conninfo(self) -> str:
        return make_conninfo(host=self.db_host, port=self.db_port, dbname=self.db_name, user=self.db_username,
                             password=self.db_password, connect_timeout=5, options=f"-c search_path={SCHEMA}")

    @staticmethod
    def from_env() -> "Settings":
        return Settings(
            db_host=os.getenv("DB_HOST", "localhost"),
            db_port=int(os.getenv("DB_PORT", "5439")),
            db_name=os.getenv("DB_NAME", "smart_health"),
            db_username=os.getenv("DB_USERNAME", "postgres"),
            db_password=os.getenv("DB_PASSWORD", "postgres"),
            db_pool_size=max(1, int(os.getenv("DB_POOL_SIZE", "5"))),
            user_service_url=os.getenv("USER_SERVICE_URL", "http://localhost:8081"),
            appointment_service_url=os.getenv("APPOINTMENT_SERVICE_URL", "http://localhost:8083"),
            medical_record_service_url=os.getenv("MEDICAL_RECORD_SERVICE_URL", "http://localhost:8085"),
            service_timeout_seconds=float(os.getenv("SERVICE_TIMEOUT_SECONDS", "10")),
            openai_api_key=os.getenv("OPENAI_API_KEY", ""),
            openai_model=os.getenv("OPENAI_MODEL", "gpt-4.1-mini"),
            openai_timeout_seconds=float(os.getenv("OPENAI_TIMEOUT_SECONDS", "60")),
            max_message_length=max(1, int(os.getenv("MAX_MESSAGE_LENGTH", "2000"))),
            host=os.getenv("HOST", "0.0.0.0"),
            port=int(os.getenv("PORT", "8091")),
            log_level=os.getenv("LOG_LEVEL", "INFO"),
        )
