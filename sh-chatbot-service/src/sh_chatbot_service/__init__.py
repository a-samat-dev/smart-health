import logging

import uvicorn

from sh_chatbot_service.api import create_app
from sh_chatbot_service.config import Settings


def main() -> None:
    settings = Settings.from_env()
    logging.basicConfig(level=settings.log_level, format="%(asctime)s %(levelname)-5s [%(name)s] %(message)s")
    # These log every request themselves; the service says what matters.
    for noisy in ("httpx", "httpcore", "openai", "psycopg"):
        logging.getLogger(noisy).setLevel(logging.WARNING)
    uvicorn.run(create_app(settings), host=settings.host, port=settings.port, log_level=settings.log_level.lower())
