import pytest

from sh_dummy_appointment_recommender.config import Settings
from sh_dummy_appointment_recommender.retry import backoff_delays, with_retry

SETTINGS = Settings(max_attempts=3, retry_initial_delay=0.01, retry_multiplier=2, retry_max_delay=0.015)


def test_delays_grow_up_to_the_maximum():
    assert backoff_delays(Settings(max_attempts=5, retry_initial_delay=1, retry_multiplier=2, retry_max_delay=5)) \
           == [1, 2, 4, 5]


async def test_gives_up_after_the_last_attempt():
    calls = []

    async def failing():
        calls.append(1)
        raise ConnectionError("down")

    with pytest.raises(ConnectionError):
        await with_retry(SETTINGS, "test", failing)
    assert len(calls) == 3


async def test_returns_once_a_retry_succeeds():
    calls = []

    async def flaky():
        calls.append(1)
        if len(calls) < 2:
            raise ConnectionError("down")
        return "ok"

    assert await with_retry(SETTINGS, "test", flaky) == "ok"
    assert len(calls) == 2
