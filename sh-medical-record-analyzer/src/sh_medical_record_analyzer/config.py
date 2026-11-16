"""Settings, read from environment variables, with defaults for a local RabbitMQ from infra/docker-compose.yml."""

import os
from dataclasses import dataclass

# The exchange for medical record events, shared with sh-medical-record-service and sh-notification-service.
MEDICAL_RECORDS_EXCHANGE = "medical-records"
# What sh-medical-record-service sends, the whole record, once the patient asks for the record to be analyzed.
MEDICAL_RECORD_ANALYSIS_REQUESTED_ROUTING_KEY = "medical-record.analysis-requested"
# What this service sends once it has analyzed a record, for sh-medical-record-service, which stores it, and
# sh-notification-service, which tells the patient.
MEDICAL_RECORD_ANALYZED_ROUTING_KEY = "medical-record.analyzed"
# This service's queue of records to analyze; it declares and owns it.
MEDICAL_RECORD_ANALYSIS_REQUESTED_QUEUE = "medical-record-analyzer.medical-record-analysis-requested"
# Where a record goes when it cannot be analyzed, to be looked at instead of being lost or retried forever.
MEDICAL_RECORD_ANALYSIS_REQUESTED_DEAD_LETTER_QUEUE = MEDICAL_RECORD_ANALYSIS_REQUESTED_QUEUE + ".dlq"


@dataclass(frozen=True)
class Settings:
    rabbitmq_url: str
    # How many messages it works on at once.
    prefetch_count: int
    # Each record is tried this many times in all, waiting retry_initial_delay, then twice as long each time,
    # up to retry_max_delay, before it goes to the dead-letter queue.
    max_attempts: int
    retry_initial_delay: float
    retry_multiplier: float
    retry_max_delay: float
    log_level: str
    openai_api_key: str = ""
    openai_model: str = "gpt-4.1-mini"
    reminder_horizon_days: int = 7

    @staticmethod
    def from_env() -> "Settings":
        return Settings(
            rabbitmq_url=os.getenv("RABBITMQ_URL", "amqp://guest:guest@localhost:5672/"),
            prefetch_count=int(os.getenv("PREFETCH_COUNT", "10")),
            max_attempts=int(os.getenv("RETRY_MAX_ATTEMPTS", "4")),
            retry_initial_delay=float(os.getenv("RETRY_INITIAL_DELAY_SECONDS", "1")),
            retry_multiplier=float(os.getenv("RETRY_MULTIPLIER", "2")),
            retry_max_delay=float(os.getenv("RETRY_MAX_DELAY_SECONDS", "10")),
            log_level=os.getenv("LOG_LEVEL", "INFO"),
            openai_api_key=os.getenv("OPENAI_API_KEY", ""),
            openai_model=os.getenv("OPENAI_MODEL", "gpt-4.1-mini"),
            reminder_horizon_days=max(1, min(30, int(os.getenv("REMINDER_HORIZON_DAYS", "7")))),
        )
