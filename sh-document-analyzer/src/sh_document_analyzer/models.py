"""What the model returns for a document, and what the API answers with."""

from datetime import date, datetime
from typing import Literal

from pydantic import BaseModel, ConfigDict, Field, field_validator
from pydantic.alias_generators import to_camel


class Finding(BaseModel):
    """A measured value or another result the document lists, as it is written there."""

    model_config = ConfigDict(extra="forbid", alias_generator=to_camel, populate_by_name=True)

    name: str = Field(min_length=1, max_length=200)
    value: str | None = Field(max_length=200)
    unit: str | None = Field(max_length=50)
    reference_range: str | None = Field(max_length=200)
    # As the document marks it, or as its reference range shows; null when neither says.
    flag: Literal["LOW", "NORMAL", "HIGH", "ABNORMAL"] | None


class DocumentContent(BaseModel):
    """What the model read in the document. Every field is required, as OpenAI's structured outputs want."""

    model_config = ConfigDict(extra="forbid", alias_generator=to_camel, populate_by_name=True)

    document_type: str = Field(min_length=1, max_length=100)
    title: str = Field(min_length=1, max_length=255)
    # YYYY-MM-DD, when the document was issued, or null.
    document_date: str | None
    # ISO 639-1, such as "ru".
    language: str = Field(min_length=2, max_length=10)
    summary: str = Field(min_length=1, max_length=4000)
    findings: list[Finding] = Field(max_length=300)

    @field_validator("document_date")
    @classmethod
    def _iso_date_or_none(cls, value: str | None) -> str | None:
        # A date the model could not read exactly is dropped rather than guessed.
        if value is None:
            return None
        try:
            return date.fromisoformat(value).isoformat()
        except ValueError:
            return None


class DocumentAnalysis(DocumentContent):
    """The API's answer: the content, and how it was made."""

    page_count: int
    model: str
    analyzed_at: datetime


class ApiError(BaseModel):
    detail: str
