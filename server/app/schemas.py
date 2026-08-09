"""Pydantic request/response schemas."""
from datetime import datetime
from typing import Optional

from pydantic import BaseModel, Field


class EventIn(BaseModel):
    """A cheat flag reported by an agent. `server_key` is read from the
    Authorization header, so it is not part of the payload."""

    player_name: str = Field(..., max_length=36)
    player_uuid: str = Field(default="", max_length=64)
    flag_type: str = Field(..., max_length=64)
    level: str = Field(default="info")
    detail: str = Field(default="", max_length=4000)
    position: str = Field(default="", max_length=96)


class EventOut(EventIn):
    id: int
    server_id: int
    created_at: datetime

    model_config = {"from_attributes": True}


class BanIn(BaseModel):
    player_name: str = Field(..., max_length=36)
    player_uuid: str = Field(default="", max_length=64)
    reason: str = Field(default="", max_length=255)
    evidence: str = Field(default="", max_length=8000)
    status: str = Field(default="active")


class BanOut(BanIn):
    id: int
    server_id: int
    created_at: Optional[datetime] = None
    expires_at: Optional[datetime] = None

    model_config = {"from_attributes": True}


class ServerIn(BaseModel):
    name: str = Field(..., max_length=120)
    owner_email: str = Field(..., max_length=255)
    plan: str = Field(default="free", max_length=32)
    max_players: int = Field(default=100, ge=1)


class ServerOut(BaseModel):
    id: int
    name: str
    owner_email: str
    api_key: str
    plan: str
    max_players: int
    created_at: Optional[datetime] = None

    model_config = {"from_attributes": True}


class Message(BaseModel):
    detail: str