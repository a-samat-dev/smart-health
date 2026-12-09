"""Retrying with exponential backoff, for calls to PostgreSQL, the services, OpenAI and RabbitMQ that can fail for a
moment."""

import asyncio
import logging
from collections.abc import Awaitable, Callable

from sh_dummy_appointment_recommender.config import Settings

log = logging.getLogger(__name__)


def backoff_delays(settings: Settings) -> list[float]:
    """The pauses between attempts: retry_initial_delay, growing by retry_multiplier, at most retry_max_delay."""
    return [min(settings.retry_initial_delay * settings.retry_multiplier ** n, settings.retry_max_delay)
            for n in range(settings.max_attempts - 1)]


async def with_retry[T](settings: Settings, what: str, call: Callable[[], Awaitable[T]]) -> T:
    """Runs the call, retrying it with backoff; raises its last error."""
    delays = backoff_delays(settings)
    for attempt in range(1, settings.max_attempts + 1):
        try:
            return await call()
        except Exception as ex:
            if attempt == settings.max_attempts:
                raise
            delay = delays[attempt - 1]
            log.warning("Attempt %d to %s failed, retrying in %.1fs: %s", attempt, what, delay, ex)
            await asyncio.sleep(delay)
    raise AssertionError("unreachable")
