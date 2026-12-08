"""Runs the repository's SQL on PostgreSQL in Docker, with sh-appointment-service's own Flyway migrations, so a
change to that schema that breaks this job fails here. Skipped when Docker is not running."""

import uuid
from datetime import UTC, datetime, timedelta
from pathlib import Path

import psycopg
import pytest

from sh_dummy_appointment_recommender.appointment_repository import AppointmentRepository
from sh_dummy_appointment_recommender.config import APPOINTMENT_SCHEMA

MIGRATIONS = Path(__file__).parents[2] / "sh-appointment-service/src/main/resources/db/migration"
NOW = datetime.now(UTC).replace(microsecond=0)


def _docker_running() -> bool:
    try:
        import docker
        docker.from_env().ping()
        return True
    except Exception:
        return False


pytestmark = pytest.mark.skipif(not _docker_running(), reason="Docker is not running")


@pytest.fixture(scope="module")
def conninfo():
    from testcontainers.community.postgres import PostgresContainer

    with PostgresContainer("postgres:18-alpine", driver=None) as postgres:
        url = postgres.get_connection_url()
        with psycopg.connect(url, autocommit=True) as connection:
            # As Flyway does: the service's schema, then its migrations in order.
            connection.execute(f"CREATE SCHEMA {APPOINTMENT_SCHEMA}")
            connection.execute(f"SET search_path TO {APPOINTMENT_SCHEMA}")
            for migration in sorted(MIGRATIONS.glob("V*__*.sql"), key=lambda path: int(path.name[1:].split("__")[0])):
                connection.execute(migration.read_text())
        yield url


def insert(conninfo: str, start_time: datetime, status: str = "BOOKED", recommendation: str | None = None) -> uuid.UUID:
    appointment_id = uuid.uuid4()
    with psycopg.connect(conninfo) as connection:
        connection.execute(f"""
            INSERT INTO {APPOINTMENT_SCHEMA}.appointments (id, doctor_id, doctor_name, client_id, client_name,
                specialization_id, specialization_name, start_time, end_time, notes, status, recommendation,
                created_at, updated_at)
            VALUES (%s, %s, 'Aigerim Nurlanova', %s, 'Dana Omarova', 3, 'Cardiologist', %s, %s, 'Headache', %s, %s,
                now(), now())""",
            (appointment_id, uuid.uuid4(), uuid.uuid4(), start_time, start_time + timedelta(minutes=30), status,
             recommendation))
    return appointment_id


async def test_finds_only_booked_appointments_of_the_period_without_a_recommendation(conninfo):
    recent = insert(conninfo, NOW - timedelta(minutes=20))
    old = insert(conninfo, NOW - timedelta(hours=3))
    cancelled = insert(conninfo, NOW - timedelta(minutes=10), status="CANCELLED_BY_DOCTOR")
    recommended = insert(conninfo, NOW - timedelta(minutes=5), recommendation="Rest.")

    found = await AppointmentRepository(conninfo).find_booked_without_recommendation(NOW - timedelta(hours=1), NOW)

    ids = [appointment.id for appointment in found]
    assert recent in ids
    assert old not in ids and cancelled not in ids and recommended not in ids
    [appointment] = [appointment for appointment in found if appointment.id == recent]
    assert appointment.specialization_name == "Cardiologist"
    assert appointment.notes == "Headache"


async def test_saves_the_recommendation_with_a_history_row(conninfo):
    appointment_id = insert(conninfo, NOW - timedelta(minutes=15))

    saved = await AppointmentRepository(conninfo).save_recommendation(appointment_id, "Drink enough water.")

    assert saved.id == appointment_id
    event = saved.to_event()
    assert event["recommendation"] == "Drink enough water."
    assert event["recommendedAt"].endswith("Z")
    assert event["status"] == "BOOKED"
    with psycopg.connect(conninfo) as connection:
        history = connection.execute(f"""
            SELECT action, changed_by, status, recommendation
            FROM {APPOINTMENT_SCHEMA}.appointment_history WHERE appointment_id = %s""", (appointment_id,)).fetchall()
    assert history == [("RECOMMENDATION_ADDED", None, "BOOKED", "Drink enough water.")]


async def test_does_not_overwrite_or_touch_appointments_that_are_not_booked(conninfo):
    repository = AppointmentRepository(conninfo)
    cancelled = insert(conninfo, NOW - timedelta(minutes=15), status="CANCELLED_BY_PATIENT")
    recommended = insert(conninfo, NOW - timedelta(minutes=15), recommendation="Rest.")

    assert await repository.save_recommendation(cancelled, "Walk.") is None
    assert await repository.save_recommendation(recommended, "Walk.") is None
    with psycopg.connect(conninfo) as connection:
        rows = connection.execute(f"""
            SELECT recommendation FROM {APPOINTMENT_SCHEMA}.appointments WHERE id IN (%s, %s) ORDER BY recommendation""",
            (cancelled, recommended)).fetchall()
        history = connection.execute(f"""
            SELECT count(*) FROM {APPOINTMENT_SCHEMA}.appointment_history WHERE appointment_id IN (%s, %s)""",
            (cancelled, recommended)).fetchone()
    assert rows == [("Rest.",), (None,)]
    assert history == (0,)
