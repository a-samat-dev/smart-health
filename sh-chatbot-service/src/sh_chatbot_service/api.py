"""The HTTP API, reached through the gateway at /chatbot-service/**: a patient's conversations with the assistant."""

import asyncio
import logging
import time
import uuid
from collections.abc import AsyncIterator
from contextlib import asynccontextmanager
from datetime import UTC, datetime
from http import HTTPStatus
from weakref import WeakValueDictionary

import httpx
from fastapi import Depends, FastAPI, Header, HTTPException, Query, Request, Response, status
from fastapi.exceptions import RequestValidationError
from fastapi.responses import JSONResponse
from langchain_core.language_models import BaseChatModel
from langchain_core.messages import HumanMessage
from langgraph.checkpoint.postgres.aio import AsyncPostgresSaver
from openai import OpenAIError
from psycopg.rows import dict_row
from psycopg_pool import AsyncConnectionPool
from pydantic import BaseModel, ConfigDict, Field
from pydantic.alias_generators import to_camel

from sh_chatbot_service.chatbot import Conversations, build_agent, chat_model
from sh_chatbot_service.config import Settings
from sh_chatbot_service.tools import User, build_tools

log = logging.getLogger(__name__)


class ApiModel(BaseModel):
    model_config = ConfigDict(alias_generator=to_camel, populate_by_name=True)


class ConversationResponse(ApiModel):
    id: uuid.UUID
    title: str | None
    created_at: datetime
    updated_at: datetime


class MessageResponse(ApiModel):
    role: str
    content: str
    created_at: datetime


class ConversationDetails(ConversationResponse):
    messages: list[MessageResponse]


class ApiError(BaseModel):
    """Body of every error response, the same as the Java services', so the apps show its message."""
    timestamp: datetime
    status: int
    error: str
    message: str
    path: str
    details: list[str] | None = None


def _error(request: Request, code: int, message: str, details: list[str] | None = None) -> JSONResponse:
    body = ApiError(timestamp=datetime.now(UTC), status=code, error=HTTPStatus(code).phrase, message=message,
                    path=request.url.path, details=details)
    return JSONResponse(body.model_dump(mode="json", exclude_none=True), status_code=code)


def create_app(settings: Settings, model: BaseChatModel | None = None,
               transport: httpx.AsyncBaseTransport | None = None) -> FastAPI:
    """model and transport stand in for OpenAI and the other services in tests."""
    state: dict = {}
    # One answer at a time per conversation, so two questions sent together do not mix their memory.
    locks: WeakValueDictionary[str, asyncio.Lock] = WeakValueDictionary()

    @asynccontextmanager
    async def lifespan(_: FastAPI) -> AsyncIterator[None]:
        # LangGraph's checkpointer needs autocommit and dict rows; prepared statements are off for PgBouncer.
        async with AsyncConnectionPool(settings.db_conninfo, min_size=1, max_size=settings.db_pool_size, open=False,
                                       kwargs={"autocommit": True, "row_factory": dict_row,
                                               "prepare_threshold": None}) as pool, \
                httpx.AsyncClient(timeout=settings.service_timeout_seconds,
                                  transport=transport or httpx.AsyncHTTPTransport(retries=2)) as http:
            conversations = Conversations(pool)
            await conversations.create_tables()
            checkpointer = AsyncPostgresSaver(pool)
            await checkpointer.setup()
            state["conversations"] = conversations
            state["checkpointer"] = checkpointer
            state["tools"] = build_tools(settings, http)
            state["agent"] = None if model is None and not settings.openai_api_key else \
                build_agent(model or chat_model(settings), state["tools"], checkpointer)
            log.info("Assistant ready: model %s, OpenAI key %s", settings.openai_model,
                     "set" if settings.openai_api_key or model else "MISSING")
            yield

    app = FastAPI(
        title="sh-chatbot-service",
        version="v1",
        description="A patient's conversations with the Smart Health assistant, which answers questions about their "
                    "visits, doctors' recommendations, documents and appointments. Through the gateway, with an "
                    "access token.",
        lifespan=lifespan,
        responses={400: {"model": ApiError}, 401: {"model": ApiError}, 403: {"model": ApiError}},
    )

    @app.exception_handler(HTTPException)
    async def http_error(request: Request, ex: HTTPException) -> JSONResponse:
        return _error(request, ex.status_code, str(ex.detail))

    @app.exception_handler(RequestValidationError)
    async def validation_error(request: Request, ex: RequestValidationError) -> JSONResponse:
        details = [f"{'.'.join(str(part) for part in e['loc'][1:])}: {e['msg']}" for e in ex.errors()]
        return _error(request, status.HTTP_400_BAD_REQUEST, "The request is not valid", details)

    def current_user(x_user_id: str | None = Header(default=None, include_in_schema=False),
                     x_user_roles: str | None = Header(default=None, include_in_schema=False)) -> User:
        if not x_user_id:
            raise HTTPException(status.HTTP_401_UNAUTHORIZED, "Sign in to talk to the assistant")
        if "PATIENT" not in (x_user_roles or "").split(","):
            raise HTTPException(status.HTTP_403_FORBIDDEN, "Only patients can talk to the assistant")
        return User(id=x_user_id, roles=x_user_roles)

    async def owned(conversation_id: uuid.UUID, user: User) -> dict:
        conversation = await state["conversations"].get(str(conversation_id), user.id)
        if conversation is None:
            raise HTTPException(status.HTTP_404_NOT_FOUND, "No such conversation")
        return conversation

    @app.get("/health", tags=["Health"])
    async def health() -> dict:
        return {"status": "UP"}

    @app.post("/api/v1/conversations", tags=["Conversations"], summary="Start a conversation",
              status_code=status.HTTP_201_CREATED, response_model=ConversationResponse)
    async def create_conversation(response: Response, user: User = Depends(current_user)) -> dict:
        conversation = await state["conversations"].create(user.id)
        response.headers["Location"] = f"/api/v1/conversations/{conversation['id']}"
        return conversation

    @app.get("/api/v1/conversations", tags=["Conversations"], summary="List your conversations, latest first",
             response_model=list[ConversationResponse])
    async def list_conversations(limit: int = Query(20, ge=1, le=100), user: User = Depends(current_user)) -> list:
        return await state["conversations"].list(user.id, limit)

    @app.get("/api/v1/conversations/{conversation_id}", tags=["Conversations"],
             summary="Get a conversation with its messages", response_model=ConversationDetails,
             responses={404: {"model": ApiError}})
    async def get_conversation(conversation_id: uuid.UUID, user: User = Depends(current_user)) -> dict:
        conversation = await owned(conversation_id, user)
        return {**conversation, "messages": await state["conversations"].messages(str(conversation_id))}

    @app.delete("/api/v1/conversations/{conversation_id}", tags=["Conversations"],
                summary="Delete a conversation and everything the assistant remembers of it",
                status_code=status.HTTP_204_NO_CONTENT, responses={404: {"model": ApiError}})
    async def delete_conversation(conversation_id: uuid.UUID, user: User = Depends(current_user)) -> Response:
        await owned(conversation_id, user)
        await state["checkpointer"].adelete_thread(str(conversation_id))
        await state["conversations"].delete(str(conversation_id))
        return Response(status_code=status.HTTP_204_NO_CONTENT)

    class Question(BaseModel):
        content: str = Field(min_length=1, max_length=settings.max_message_length)

    @app.post("/api/v1/conversations/{conversation_id}/messages", tags=["Conversations"],
              summary="Ask the assistant", status_code=status.HTTP_201_CREATED, response_model=MessageResponse,
              description="Answers once the assistant has looked up what it needs, usually within seconds.",
              responses={404: {"model": ApiError}, 502: {"model": ApiError, "description": "OpenAI failed"},
                         503: {"model": ApiError, "description": "OPENAI_API_KEY is not set"}})
    async def ask(conversation_id: uuid.UUID, question: Question, user: User = Depends(current_user)) -> dict:
        await owned(conversation_id, user)
        agent = state["agent"]
        if agent is None:
            raise HTTPException(status.HTTP_503_SERVICE_UNAVAILABLE, "The assistant is not configured")
        thread = str(conversation_id)
        lock = locks.setdefault(thread, asyncio.Lock())
        async with lock:
            started = time.monotonic()
            try:
                result = await agent.ainvoke({"messages": [HumanMessage(question.content)]},
                                             config={"configurable": {"thread_id": thread}, "recursion_limit": 25},
                                             context=user)
            except OpenAIError as ex:
                # Neither the question nor the answer is logged: they are about the user's health.
                log.warning("OpenAI failed in conversation %s after %d ms: %s", thread, _ms(started),
                            type(ex).__name__)
                raise HTTPException(status.HTTP_502_BAD_GATEWAY, "The assistant failed, please try again") from ex
            answer = result["messages"][-1].text.strip() or "Sorry, I could not answer that. Please try again."
            log.info("Answered in conversation %s in %d ms", thread, _ms(started))
            return await state["conversations"].add_exchange(thread, question.content, answer)

    return app


def _ms(started: float) -> int:
    return round((time.monotonic() - started) * 1000)
