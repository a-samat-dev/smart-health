import logging

import uvicorn

from sh_dummy_appointment_recommender.api import create_app
from sh_dummy_appointment_recommender.config import Settings


def main() -> None:
    settings = Settings.from_env()
    logging.basicConfig(level=settings.log_level, format="%(asctime)s %(levelname)-5s [%(name)s] %(message)s")
    # These log every request and reconnect attempt themselves; the job says what matters.
    for noisy in ("aio_pika", "aiormq", "httpx", "httpcore", "openai", "psycopg"):
        logging.getLogger(noisy).setLevel(logging.WARNING)
    # uvicorn stops the app on SIGINT and SIGTERM, which stops the schedule.
    uvicorn.run(create_app(settings), host=settings.host, port=settings.port, log_level=settings.log_level.lower())
