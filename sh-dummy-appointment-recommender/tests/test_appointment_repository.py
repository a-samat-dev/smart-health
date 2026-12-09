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


def insert(conninfo: str, start_time: datetime, status: str = "BOOKED") -> uuid.UUID:
    appointment_id = uuid.uuid4()
    with psycopg.connect(conninfo) as connection:
        connection.execute(f"""
            INSERT INTO {APPOINTMENT_SCHEMA}.appointments (id, doctor_id, client_id, specialization_id, start_time,
                end_time, notes, status, created_at, updated_at)
            VALUES (%s, %s, %s, 3, %s, %s, 'Headache', %s, now(), now())""",
            (appointment_id, uuid.uuid4(), uuid.uuid4(), start_time, start_time + timedelta(minutes=30), status))
    return appointment_id


async def test_finds_only_booked_appointments_of_the_period(conninfo):
    recent = insert(conninfo, NOW - timedelta(minutes=20))
    old = insert(conninfo, NOW - timedelta(hours=3))
    cancelled = insert(conninfo, NOW - timedelta(minutes=10), status="CANCELLED_BY_DOCTOR")
    completed = insert(conninfo, NOW - timedelta(minutes=5), status="COMPLETED")

    found = await AppointmentRepository(conninfo).find_booked(NOW - timedelta(hours=1), NOW)

    ids = [appointment.id for appointment in found]
    assert recent in ids
    assert old not in ids and cancelled not in ids and completed not in ids
    [appointment] = [appointment for appointment in found if appointment.id == recent]
    assert appointment.specialization_id == 3
    assert appointment.notes == "Headache"


async def test_completes_the_appointment_and_adds_a_history_row(conninfo):
    appointment_id = insert(conninfo, NOW - timedelta(minutes=15))

    completed = await AppointmentRepository(conninfo).complete(appointment_id)

    assert completed.id == appointment_id
    event = completed.to_event()
    assert event["status"] == "COMPLETED"
    assert event["updatedAt"].endswith("Z")
    assert completed.row["updated_at"] > completed.row["created_at"]
    with psycopg.connect(conninfo) as connection:
        history = connection.execute(f"""
            SELECT action, changed_by, status
            FROM {APPOINTMENT_SCHEMA}.appointment_history WHERE appointment_id = %s""", (appointment_id,)).fetchall()
    assert history == [("RECOMMENDATION_ADDED", None, "COMPLETED")]


async def test_does_not_touch_appointments_that_are_not_booked(conninfo):
    repository = AppointmentRepository(conninfo)
    cancelled = insert(conninfo, NOW - timedelta(minutes=15), status="CANCELLED_BY_PATIENT")

    assert await repository.complete(cancelled) is None
    with psycopg.connect(conninfo) as connection:
        status = connection.execute(f"""
            SELECT status FROM {APPOINTMENT_SCHEMA}.appointments WHERE id = %s""", (cancelled,)).fetchone()
        history = connection.execute(f"""
            SELECT count(*) FROM {APPOINTMENT_SCHEMA}.appointment_history WHERE appointment_id = %s""",
            (cancelled,)).fetchone()
    assert status == ("CANCELLED_BY_PATIENT",)
    assert history == (0,)
