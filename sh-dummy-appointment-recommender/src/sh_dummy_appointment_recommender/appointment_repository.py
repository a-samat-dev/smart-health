"""Reads and writes sh-appointment-service's tables directly.

This is a temporary shortcut: the job shares sh-appointment-service's schema instead of calling its API. That
service's Flyway migrations own the tables. The job reads booked appointments and, once their visit has a
recommendation in sh-medical-record-service, completes them. Each call opens its own connection, so a retry after a
dropped connection starts clean.
"""

from datetime import datetime
from uuid import UUID

import psycopg
from psycopg.rows import dict_row

from sh_dummy_appointment_recommender.appointments import Appointment
from sh_dummy_appointment_recommender.config import APPOINTMENT_SCHEMA

_COLUMNS = """id, doctor_id, client_id, specialization_id, clinic_id, start_time, end_time, notes, status, created_at,
    updated_at"""

_FIND_BOOKED = f"""
    SELECT {_COLUMNS}
    FROM {APPOINTMENT_SCHEMA}.appointments
    WHERE status = 'BOOKED' AND start_time >= %(start_from)s AND start_time < %(start_to)s
    ORDER BY start_time, id"""

# One statement, so the COMPLETED status and its history row are saved together or not at all. The condition makes
# it skip an appointment that was cancelled, or completed, since it was read.
_COMPLETE = f"""
    WITH updated AS (
        UPDATE {APPOINTMENT_SCHEMA}.appointments
        SET status = 'COMPLETED', updated_at = now()
        WHERE id = %(id)s AND status = 'BOOKED'
        RETURNING {_COLUMNS}
    ), history AS (
        INSERT INTO {APPOINTMENT_SCHEMA}.appointment_history
            (appointment_id, action, changed_by, status, start_time, end_time, notes, changed_at)
        SELECT id, 'RECOMMENDATION_ADDED', NULL, status, start_time, end_time, notes, updated_at
        FROM updated
    )
    SELECT {_COLUMNS} FROM updated"""


class AppointmentRepository:

    def __init__(self, conninfo: str):
        self._conninfo = conninfo

    async def find_booked(self, start_from: datetime, start_to: datetime) -> list[Appointment]:
        """Booked appointments that start within [start_from, start_to)."""
        async with await psycopg.AsyncConnection.connect(self._conninfo, row_factory=dict_row) as connection:
            cursor = await connection.execute(_FIND_BOOKED, {"start_from": start_from, "start_to": start_to})
            return [Appointment.from_row(row) for row in await cursor.fetchall()]

    async def complete(self, appointment_id: UUID) -> Appointment | None:
        """
        Marks the appointment COMPLETED, now that its visit has a recommendation, and records it in the appointment's
        history as the system's change. Returns the appointment as it is now, or None if it is no longer booked.
        """
        async with await psycopg.AsyncConnection.connect(self._conninfo, row_factory=dict_row) as connection:
            cursor = await connection.execute(_COMPLETE, {"id": appointment_id})
            row = await cursor.fetchone()
            return Appointment.from_row(row) if row else None
