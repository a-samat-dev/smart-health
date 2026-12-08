from datetime import UTC, datetime

import pytest
from fastapi.testclient import TestClient

from fakes import FakeExchange, FakeOpenAI, FakeRepository, appointment_row

from sh_dummy_appointment_recommender.api import create_app, cron_trigger
from sh_dummy_appointment_recommender.appointment_event_publisher import AppointmentEventPublisher
from sh_dummy_appointment_recommender.config import Settings
from sh_dummy_appointment_recommender.recommendation_generator import RecommendationGenerator
from sh_dummy_appointment_recommender.recommendation_job import RecommendationJob

SETTINGS = Settings(max_attempts=2, retry_initial_delay=0.01, retry_multiplier=2, retry_max_delay=0.02)


def client_with(repository: FakeRepository, exchange: FakeExchange) -> TestClient:
    job = RecommendationJob(SETTINGS, repository, RecommendationGenerator(SETTINGS, FakeOpenAI()),
                            AppointmentEventPublisher(exchange))
    return TestClient(create_app(SETTINGS, job))


def test_a_run_started_by_hand_does_what_the_scheduled_one_does():
    row = appointment_row()
    exchange = FakeExchange()
    client = client_with(FakeRepository([row]), exchange)

    response = client.post("/api/v1/runs")

    assert response.status_code == 200
    assert response.json() == {"recommended": 1}
    assert row["recommendation"] == "Walk 30 minutes a day and follow your doctor's advice."
    assert len(exchange.published) == 1


def test_a_second_run_skips_the_appointments_that_have_a_recommendation():
    exchange = FakeExchange()
    client = client_with(FakeRepository([appointment_row()]), exchange)

    client.post("/api/v1/runs")
    response = client.post("/api/v1/runs")

    assert response.json() == {"recommended": 0}
    assert len(exchange.published) == 1


def test_answers_503_when_the_appointments_cannot_be_read():
    client = client_with(FakeRepository([appointment_row()], failures=5), FakeExchange())

    response = client.post("/api/v1/runs")

    assert response.status_code == 503
    assert response.json() == {"detail": "Could not read the appointments, try again soon"}


def test_answers_503_until_connected_to_rabbitmq():
    # Without a job and without starting the app, it has not connected yet.
    client = TestClient(create_app(SETTINGS))

    response = client.post("/api/v1/runs")

    assert response.status_code == 503
    assert client.get("/health").json() == {"status": "UP"}


def test_runs_at_the_start_of_every_hour():
    trigger = cron_trigger(Settings())

    assert trigger.get_next_fire_time(None, datetime(2026, 12, 9, 14, 23, tzinfo=UTC)) == datetime(
        2026, 12, 9, 15, 0, tzinfo=UTC)
    assert trigger.get_next_fire_time(None, datetime(2026, 12, 9, 23, 0, 1, tzinfo=UTC)) == datetime(
        2026, 12, 10, 0, 0, tzinfo=UTC)


def test_a_wrong_schedule_stops_the_service_at_start():
    with pytest.raises(ValueError):
        create_app(Settings(cron="every hour"))
