import asyncio
import logging
import signal

from sh_medical_record_analyzer.config import Settings
from sh_medical_record_analyzer.medical_record_listener import Worker


async def _run(settings: Settings) -> None:
    stop = asyncio.Event()
    loop = asyncio.get_running_loop()
    for stop_signal in (signal.SIGINT, signal.SIGTERM):
        loop.add_signal_handler(stop_signal, stop.set)
    await Worker(settings).run(stop)


def main() -> None:
    settings = Settings.from_env()
    logging.basicConfig(level=settings.log_level, format="%(asctime)s %(levelname)-5s [%(name)s] %(message)s")
    # aio-pika logs every reconnect attempt itself; the worker says what matters.
    logging.getLogger("aio_pika").setLevel(logging.WARNING)
    logging.getLogger("aiormq").setLevel(logging.WARNING)
    asyncio.run(_run(settings))
