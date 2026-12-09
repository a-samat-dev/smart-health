"""The HTTP API: POST /api/v1/runs starts a run by hand, the same run the schedule starts. Public, through the
gateway, while this service is a stand-in."""

import asyncio
import logging
from collections.abc import AsyncIterator
from contextlib import asynccontextmanager

from apscheduler.schedulers.asyncio import AsyncIOScheduler
from apscheduler.triggers.cron import CronTrigger
from fastapi import FastAPI, HTTPException, status
from pydantic import BaseModel

from sh_dummy_appointment_recommender.config import Settings
from sh_dummy_appointment_recommender.recommendation_job import RecommendationJob

log = logging.getLogger(__name__)


class RunResult(BaseModel):
    # How many appointments got a recommendation in this run.
    recommended: int


class ApiError(BaseModel):
    detail: str


def create_app(settings: Settings, job: RecommendationJob | None = None) -> FastAPI:
    """With a job given, as tests do, it runs only when asked; otherwise it connects and runs on schedule too."""
    jobs: dict[str, RecommendationJob | None] = {"current": job}
    # Built now, so a wrong RECOMMENDATION_CRON stops the service at start.
    trigger = cron_trigger(settings)

    @asynccontextmanager
    async def lifespan(_: FastAPI) -> AsyncIterator[None]:
        if job is not None:
            yield
            return
        stop = asyncio.Event()
        # In the background, so the API answers while RabbitMQ is still unreachable.
        scheduled = asyncio.create_task(_run_on_schedule(settings, trigger, stop, jobs))
        try:
            yield
        finally:
            stop.set()
            await scheduled

    app = FastAPI(
        title="sh-dummy-appointment-recommender",
        version="v1",
        description="Writes LLM recommendations for the booked appointments of the last hour, on a schedule or "
                    "when asked.",
        lifespan=lifespan,
    )

    @app.get("/health", tags=["Health"])
    async def health() -> dict:
        return {"status": "UP"}

    @app.post(
        "/api/v1/runs",
        tags=["Runs"],
        summary="Run the job now",
        description=f"Does what the scheduled run does: every appointment that started in the last "
                    f"{settings.lookback_minutes} minutes, is BOOKED and has no recommendation gets one and becomes "
                    "COMPLETED, and an event is sent for it. Waits for a run already going on, then answers once this run is over.",
        response_model=RunResult,
        responses={503: {"model": ApiError, "description": "RabbitMQ or the database cannot be reached"}},
    )
    async def run() -> RunResult:
        current = jobs["current"]
        if current is None:
            raise HTTPException(status.HTTP_503_SERVICE_UNAVAILABLE, "Not connected to RabbitMQ yet, try again soon")
        log.info("Run started by hand")
        try:
            # Shielded, so a client that stops waiting does not stop the run half way.
            recommended = await asyncio.shield(current.run_once())
        except Exception as ex:
            log.error("The run started by hand failed: %s", ex)
            raise HTTPException(status.HTTP_503_SERVICE_UNAVAILABLE,
                                "Could not read the appointments, try again soon") from ex
        return RunResult(recommended=recommended)

    return app


def cron_trigger(settings: Settings) -> CronTrigger:
    return CronTrigger.from_crontab(settings.cron, timezone=settings.cron_timezone)


async def _run_on_schedule(settings: Settings, trigger: CronTrigger, stop: asyncio.Event, jobs: dict) -> None:
    async with RecommendationJob.connected(settings, stop) as job:
        if job is None:
            return
        jobs["current"] = job
        scheduler = AsyncIOScheduler()
        # A run still going on when the next is due delays it (it waits for the lock) rather than overlapping it;
        # a run missed by more than 5 minutes, such as while the event loop was busy, is skipped.
        scheduler.add_job(job.run_scheduled, trigger, id="recommendations", max_instances=1, coalesce=True,
                          misfire_grace_time=300)
        scheduler.start()
        log.info("Writing recommendations on schedule '%s' (%s); next run at %s", settings.cron,
                 settings.cron_timezone, scheduler.get_job("recommendations").next_run_time)
        try:
            await stop.wait()
        finally:
            scheduler.shutdown(wait=False)
            jobs["current"] = None
            log.info("Stopped")
