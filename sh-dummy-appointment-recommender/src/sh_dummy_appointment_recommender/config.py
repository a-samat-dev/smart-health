"""Settings, read from environment variables, with defaults for a local setup (infra/docker-compose.yml)."""

import os
from dataclasses import dataclass

from psycopg.conninfo import make_conninfo

# sh-appointment-service's schema. For now this job reads and writes it directly; sh-appointment-service's Flyway
# migrations own it.
APPOINTMENT_SCHEMA = "appointment_service"
# The exchange for appointment events; this service declares it, as sh-medical-record-service does its own.
APPOINTMENTS_EXCHANGE = "appointments"
# What this service sends once it has saved a recommendation: the appointment, whole, shaped as
# sh-appointment-service's API returns it.
APPOINTMENT_RECOMMENDATION_SAVED_ROUTING_KEY = "appointment.recommendation-saved"


@dataclass(frozen=True)
class Settings:
    db_host: str = "localhost"
    db_port: int = 5439
    db_name: str = "smart_health"
    db_username: str = "postgres"
    db_password: str = "postgres"
    rabbitmq_url: str = "amqp://guest:guest@localhost:5672/"
    openai_api_key: str = ""
    openai_model: str = "gpt-4.1-mini"
    # Each run looks at the booked appointments that started in this many minutes before it.
    lookback_minutes: int = 60
    # How often the job runs. Shorter than the lookback, so a late or failed run misses nothing; appointments
    # that already have a recommendation are skipped.
    interval_minutes: int = 15
    # Every call (PostgreSQL, OpenAI, RabbitMQ) is tried this many times in all, waiting retry_initial_delay,
    # then retry_multiplier times longer each time, up to retry_max_delay.
    max_attempts: int = 4
    retry_initial_delay: float = 1
    retry_multiplier: float = 2
    retry_max_delay: float = 10
    log_level: str = "INFO"

    @property
    def db_conninfo(self) -> str:
        return make_conninfo(host=self.db_host, port=self.db_port, dbname=self.db_name, user=self.db_username,
                             password=self.db_password, connect_timeout=5)

    @staticmethod
    def from_env() -> "Settings":
        return Settings(
            db_host=os.getenv("DB_HOST", "localhost"),
            db_port=int(os.getenv("DB_PORT", "5439")),
            db_name=os.getenv("DB_NAME", "smart_health"),
            db_username=os.getenv("DB_USERNAME", "postgres"),
            db_password=os.getenv("DB_PASSWORD", "postgres"),
            rabbitmq_url=os.getenv("RABBITMQ_URL", "amqp://guest:guest@localhost:5672/"),
            openai_api_key=os.getenv("OPENAI_API_KEY", ""),
            openai_model=os.getenv("OPENAI_MODEL", "gpt-4.1-mini"),
            lookback_minutes=max(1, int(os.getenv("RECOMMENDATION_LOOKBACK_MINUTES", "60"))),
            interval_minutes=max(1, int(os.getenv("RECOMMENDATION_INTERVAL_MINUTES", "15"))),
            max_attempts=max(1, int(os.getenv("RETRY_MAX_ATTEMPTS", "4"))),
            retry_initial_delay=float(os.getenv("RETRY_INITIAL_DELAY_SECONDS", "1")),
            retry_multiplier=float(os.getenv("RETRY_MULTIPLIER", "2")),
            retry_max_delay=float(os.getenv("RETRY_MAX_DELAY_SECONDS", "10")),
            log_level=os.getenv("LOG_LEVEL", "INFO"),
        )
