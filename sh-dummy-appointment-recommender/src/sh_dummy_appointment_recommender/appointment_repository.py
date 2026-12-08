"""Reads and writes sh-appointment-service's tables directly.

This is a temporary shortcut: the job shares sh-appointment-service's schema instead of calling its API. That
service's Flyway migrations own the tables, and it never writes the recommendation columns itself, so the two do
not overwrite each other. Each call opens its own connection, so a retry after a dropped connection starts clean.
"""

from datetime import datetime
from uuid import UUID

import psycopg
from psycopg.rows import dict_row

from sh_dummy_appointment_recommender.appointments import Appointment
from sh_dummy_appointment_recommender.config import APPOINTMENT_SCHEMA

_COLUMNS = """id, doctor_id, doctor_name, client_id, client_name, specialization_id, specialization_name, clinic_id,
    clinic_name, start_time, end_time, notes, status, recommendation, recommended_at, created_at, updated_at"""

_FIND_BOOKED_WITHOUT_RECOMMENDATION = f"""
    SELECT {_COLUMNS}
    FROM {APPOINTMENT_SCHEMA}.appointments
    WHERE status = 'BOOKED' AND recommendation IS NULL
      AND start_time >= %(start_from)s AND start_time < %(start_to)s
    ORDER BY start_time, id"""

# One statement, so the recommendation and its history row are saved together or not at all. The conditions make
# it skip an appointment that was cancelled, or got a recommendation, since it was read.
_SAVE_RECOMMENDATION = f"""
    WITH updated AS (
        UPDATE {APPOINTMENT_SCHEMA}.appointments
        SET recommendation = %(recommendation)s, recommended_at = now(), updated_at = now()
        WHERE id = %(id)s AND status = 'BOOKED' AND recommendation IS NULL
        RETURNING {_COLUMNS}
    ), history AS (
        INSERT INTO {APPOINTMENT_SCHEMA}.appointment_history
            (appointment_id, action, changed_by, status, start_time, end_time, notes, recommendation, changed_at)
        SELECT id, 'RECOMMENDATION_ADDED', NULL, status, start_time, end_time, notes, recommendation, recommended_at
        FROM updated
    )
    SELECT {_COLUMNS} FROM updated"""


class AppointmentRepository:

    def __init__(self, conninfo: str):
        self._conninfo = conninfo

    async def find_booked_without_recommendation(self, start_from: datetime, start_to: datetime) -> list[Appointment]:
        """Booked appointments that start within [start_from, start_to) and have no recommendation yet."""
        async with await psycopg.AsyncConnection.connect(self._conninfo, row_factory=dict_row) as connection:
            cursor = await connection.execute(_FIND_BOOKED_WITHOUT_RECOMMENDATION,
                                              {"start_from": start_from, "start_to": start_to})
            return [Appointment.from_row(row) for row in await cursor.fetchall()]

    async def save_recommendation(self, appointment_id: UUID, recommendation: str) -> Appointment | None:
        """
        Stores the recommendation and records it in the appointment's history, as the system's change. Returns
        the appointment as it is now, or None if it is no longer booked or already has a recommendation.
        """
        async with await psycopg.AsyncConnection.connect(self._conninfo, row_factory=dict_row) as connection:
            cursor = await connection.execute(_SAVE_RECOMMENDATION,
                                              {"id": appointment_id, "recommendation": recommendation})
            row = await cursor.fetchone()
            return Appointment.from_row(row) if row else None
