"""Settings, read from environment variables."""

import os
from dataclasses import dataclass


@dataclass(frozen=True)
class Settings:
    openai_api_key: str = ""
    # A model that reads images and PDFs and supports structured outputs.
    openai_model: str = "gpt-4.1-mini"
    # How long one call to OpenAI may take; sh-medical-record-service waits 120 seconds for the whole analysis.
    openai_timeout_seconds: float = 90
    # Pages of one document, as sh-medical-record-service allows them.
    max_pages: int = 20
    max_file_bytes: int = 10 * 1024 * 1024
    host: str = "0.0.0.0"
    port: int = 8088
    log_level: str = "INFO"

    @staticmethod
    def from_env() -> "Settings":
        return Settings(
            openai_api_key=os.getenv("OPENAI_API_KEY", ""),
            openai_model=os.getenv("OPENAI_MODEL", "gpt-4.1-mini"),
            openai_timeout_seconds=float(os.getenv("OPENAI_TIMEOUT_SECONDS", "90")),
            max_pages=int(os.getenv("MAX_PAGES", "20")),
            max_file_bytes=int(os.getenv("MAX_FILE_MB", "10")) * 1024 * 1024,
            host=os.getenv("HOST", "0.0.0.0"),
            port=int(os.getenv("PORT", "8088")),
            log_level=os.getenv("LOG_LEVEL", "INFO"),
        )
