import asyncio
from datetime import UTC, datetime, timedelta
from unittest.mock import AsyncMock

from fakes import FakeExchange, FakeOpenAI, FakeRepository, FakeServices, appointment_row

from sh_dummy_appointment_recommender.appointment_event_publisher import AppointmentEventPublisher
from sh_dummy_appointment_recommender.config import APPOINTMENT_RECOMMENDATION_SAVED_ROUTING_KEY, Settings
from sh_dummy_appointment_recommender.recommendation_generator import RecommendationGenerator, chat_model
from sh_dummy_appointment_recommender.recommendation_job import RecommendationJob

SETTINGS = Settings(max_attempts=3, retry_initial_delay=0.01, retry_multiplier=2, retry_max_delay=0.05)
NOW = datetime(2026, 12, 8, 10, 0, tzinfo=UTC)
ADVICE = "Walk 30 minutes a day and follow your doctor's advice."


def job_with(repository: FakeRepository, exchange: FakeExchange, openai: FakeOpenAI | None = None,
             services: FakeServices | None = None) -> RecommendationJob:
    return RecommendationJob(SETTINGS, repository, services or FakeServices(),
                             RecommendationGenerator(SETTINGS, openai or FakeOpenAI()),
                             AppointmentEventPublisher(exchange))


async def test_reads_the_appointments_of_the_last_hour():
    repository = FakeRepository([])
    await job_with(repository, FakeExchange()).run_once(NOW)

    assert repository.periods == [(NOW - timedelta(hours=1), NOW)]


async def test_saves_the_recommendation_on_the_medical_record_completes_and_announces_the_appointment():
    row = appointment_row()
    repository = FakeRepository([row])
    services = FakeServices()
    exchange = FakeExchange()

    assert await job_with(repository, exchange, services=services).run_once(NOW) == 1

    assert services.records[row["id"]]["visitRecommendation"] == ADVICE
    assert row["status"] == "COMPLETED"
    [(routing_key, body, message)] = exchange.published
    assert routing_key == APPOINTMENT_RECOMMENDATION_SAVED_ROUTING_KEY
    assert message.content_type == "application/json"
    # Named like sh-appointment-service's API, with the recommendation from the medical record.
    assert body["id"] == str(row["id"])
    assert body["clientId"] == str(row["client_id"])
    assert body["recommendation"] == ADVICE
    assert body["recommendedAt"] == "2026-12-08T10:00:00Z"
    assert body["startTime"] == "2026-12-08T09:30:00Z"
    assert body["status"] == "COMPLETED"


async def test_sends_only_the_specialization_and_the_notes_to_openai():
    row = appointment_row(notes="Headache for a week")
    openai = FakeOpenAI()

    await job_with(FakeRepository([row]), FakeExchange(), openai).run_once(NOW)

    [messages] = openai.calls
    sent = messages[1]["content"]
    assert "Cardiologist" in sent and "Headache for a week" in sent
    for private in (str(row["client_id"]), str(row["doctor_id"]), str(row["id"])):
        assert private not in sent


def test_uses_a_varied_model_that_openai_does_not_store_and_does_not_retry_itself():
    model = chat_model(Settings(openai_api_key="test-key"))

    assert model.temperature > 0
    assert model.store is False
    assert model.max_retries == 0


async def test_retries_when_the_database_the_services_and_rabbitmq_fail_for_a_moment():
    repository = FakeRepository([appointment_row()], failures=2)
    exchange = FakeExchange(failures=2)

    assert await job_with(repository, exchange, services=FakeServices(failures=2)).run_once(NOW) == 1
    assert len(exchange.published) == 1


async def test_leaves_an_appointment_for_the_next_run_when_openai_refuses():
    row = appointment_row()
    repository = FakeRepository([row])
    services = FakeServices()
    exchange = FakeExchange()

    assert await job_with(repository, exchange, FakeOpenAI(recommendation=None, refusal="no"),
                          services).run_once(NOW) == 0

    assert services.records == {}
    assert row["status"] == "BOOKED"
    assert exchange.published == []


async def test_leaves_an_appointment_booked_when_the_medical_record_service_stays_down():
    row = appointment_row()
    repository = FakeRepository([row])

    assert await job_with(repository, FakeExchange(), services=FakeServices(failures=10)).run_once(NOW) == 0

    assert row["status"] == "BOOKED"
    assert repository.completed == []


async def test_only_completes_an_appointment_whose_visit_has_a_recommendation_already():
    row = appointment_row()
    services = FakeServices()
    services.records[row["id"]] = {"visitRecommendation": "Rest.", "visitRecommendedAt": "2026-12-08T09:00:00Z"}
    exchange = FakeExchange()

    assert await job_with(FakeRepository([row]), exchange, services=services).run_once(NOW) == 0

    assert services.records[row["id"]]["visitRecommendation"] == "Rest."
    assert row["status"] == "COMPLETED"
    assert exchange.published == []


async def test_does_not_complete_or_announce_an_appointment_cancelled_in_the_meantime():
    cancelled = appointment_row()
    repository = FakeRepository([cancelled])
    exchange = FakeExchange()
    job = job_with(repository, exchange)

    async def cancel_first(appointment, specialization):
        cancelled["status"] = "CANCELLED_BY_PATIENT"
        return "Rest."
    job._generator.generate = cancel_first

    assert await job.run_once(NOW) == 0
    assert cancelled["status"] == "CANCELLED_BY_PATIENT"
    assert exchange.published == []


async def test_does_not_save_again_when_only_announcing_fails():
    row = appointment_row()
    repository = FakeRepository([row])
    exchange = FakeExchange(failures=10)
    openai = FakeOpenAI()

    # The recommendation is saved, so it counts, though its event is lost.
    assert await job_with(repository, exchange, openai).run_once(NOW) == 1

    assert exchange.published == []
    assert len(openai.calls) == 1
    assert repository.completed == [row["id"]]


async def test_needs_an_openai_key():
    job = RecommendationJob(SETTINGS, FakeRepository([appointment_row()]), FakeServices(),
                            RecommendationGenerator(Settings(openai_api_key="")), AsyncMock())

    assert await job.run_once(NOW) == 0


async def test_runs_take_turns_so_no_appointment_is_sent_to_openai_twice():
    repository = FakeRepository([appointment_row(), appointment_row()])
    openai = FakeOpenAI()
    job = job_with(repository, FakeExchange(), openai)

    results = await asyncio.gather(job.run_once(NOW), job.run_once(NOW))

    assert sorted(results) == [0, 2]
    assert len(openai.calls) == 2


async def test_a_failed_scheduled_run_is_logged_and_does_not_stop_the_schedule():
    repository = FakeRepository([appointment_row()], failures=10)

    await job_with(repository, FakeExchange()).run_scheduled()

    assert repository.failures == 10 - SETTINGS.max_attempts
