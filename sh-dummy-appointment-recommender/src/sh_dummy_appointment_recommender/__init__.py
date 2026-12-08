import asyncio
import logging
import signal

from sh_dummy_appointment_recommender.config import Settings
from sh_dummy_appointment_recommender.recommendation_job import RecommendationJob


async def _run(settings: Settings) -> None:
    stop = asyncio.Event()
    loop = asyncio.get_running_loop()
    for stop_signal in (signal.SIGINT, signal.SIGTERM):
        loop.add_signal_handler(stop_signal, stop.set)
    await RecommendationJob.run_forever(settings, stop)


def main() -> None:
    settings = Settings.from_env()
    logging.basicConfig(level=settings.log_level, format="%(asctime)s %(levelname)-5s [%(name)s] %(message)s")
    # These log every request and reconnect attempt themselves; the job says what matters.
    for noisy in ("aio_pika", "aiormq", "httpx", "httpcore", "openai", "psycopg"):
        logging.getLogger(noisy).setLevel(logging.WARNING)
    asyncio.run(_run(settings))
