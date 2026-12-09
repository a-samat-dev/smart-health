"""Settings, read from environment variables, with defaults for a local setup (infra/docker-compose.yml)."""

import os
from dataclasses import dataclass

from psycopg.conninfo import make_conninfo

# sh-appointment-service's schema. For now this job reads booked appointments and completes them there directly;
# sh-appointment-service's Flyway migrations own it.
APPOINTMENT_SCHEMA = "appointment_service"
# The exchange for appointment events; this service declares it, as sh-medical-record-service does its own.
APPOINTMENTS_EXCHANGE = "appointments"
# What this service sends once it has saved a recommendation: the appointment's columns, shaped as
# sh-appointment-service's API names them, with the recommendation and when it was written.
APPOINTMENT_RECOMMENDATION_SAVED_ROUTING_KEY = "appointment.recommendation-saved"


@dataclass(frozen=True)
class Settings:
    db_host: str = "localhost"
    db_port: int = 5439
    db_name: str = "smart_health"
    db_username: str = "postgres"
    db_password: str = "postgres"
    rabbitmq_url: str = "amqp://guest:guest@localhost:5672/"
    # The services that own the specializations' names and the visits' recommendations.
    doctor_service_url: str = "http://localhost:8082"
    medical_record_service_url: str = "http://localhost:8085"
    http_timeout: float = 10
    openai_api_key: str = ""
    openai_model: str = "gpt-4.1-mini"
    # Each run looks at the booked appointments that started in this many minutes before it.
    lookback_minutes: int = 60
    # When the job runs, as a crontab line (minute hour day month weekday) in cron_timezone: at the start of every
    # hour, 14:00, 15:00 and so on, each run covering the hour before it.
    cron: str = "0 * * * *"
    cron_timezone: str = "UTC"
    # Every call (PostgreSQL, the services, OpenAI, RabbitMQ) is tried this many times in all, waiting retry_initial_delay,
    # then retry_multiplier times longer each time, up to retry_max_delay.
    max_attempts: int = 4
    retry_initial_delay: float = 1
    retry_multiplier: float = 2
    retry_max_delay: float = 10
    # Where the API listens.
    host: str = "0.0.0.0"
    port: int = 8089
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
            doctor_service_url=os.getenv("DOCTOR_SERVICE_URL", "http://localhost:8082"),
            medical_record_service_url=os.getenv("MEDICAL_RECORD_SERVICE_URL", "http://localhost:8085"),
            http_timeout=float(os.getenv("HTTP_TIMEOUT_SECONDS", "10")),
            openai_api_key=os.getenv("OPENAI_API_KEY", ""),
            openai_model=os.getenv("OPENAI_MODEL", "gpt-4.1-mini"),
            lookback_minutes=max(1, int(os.getenv("RECOMMENDATION_LOOKBACK_MINUTES", "60"))),
            cron=os.getenv("RECOMMENDATION_CRON", "0 * * * *"),
            cron_timezone=os.getenv("RECOMMENDATION_CRON_TIMEZONE", "UTC"),
            max_attempts=max(1, int(os.getenv("RETRY_MAX_ATTEMPTS", "4"))),
            retry_initial_delay=float(os.getenv("RETRY_INITIAL_DELAY_SECONDS", "1")),
            retry_multiplier=float(os.getenv("RETRY_MULTIPLIER", "2")),
            retry_max_delay=float(os.getenv("RETRY_MAX_DELAY_SECONDS", "10")),
            host=os.getenv("HOST", "0.0.0.0"),
            port=int(os.getenv("PORT", "8089")),
            log_level=os.getenv("LOG_LEVEL", "INFO"),
        )
