"""SQLAlchemy ORM models."""
from datetime import datetime, timezone

from sqlalchemy import Column, DateTime, ForeignKey, Index, Integer, String, Text

from .database import Base


def _now() -> datetime:
    return datetime.now(timezone.utc)


def _gen_key(prefix: str) -> str:
    """Generate a readable API key like `ag_live_8f3A…`."""
    import secrets

    return f"{prefix}_{secrets.token_urlsafe(24)}"


class Server(Base):
    """A registered Minecraft/SMP server (a billable unit)."""

    __tablename__ = "servers"

    id = Column(Integer, primary_key=True)
    name = Column(String(120), nullable=False)
    owner_email = Column(String(255), nullable=False)
    # Per-server scope so tiers/pricing can be applied.
    api_key = Column(String(96), unique=True, index=True, default=lambda: _gen_key("ag_live"))
    plan = Column(String(32), default="free")  # free | pro | enterprise
    max_players = Column(Integer, default=100)
    created_at = Column(DateTime(timezone=True), default=_now)


class Event(Base):
    """A cheat/alarm flag streamed by an agent."""

    __tablename__ = "events"
    __table_args__ = (Index("ix_events_server_time", "server_id", "created_at"),)

    id = Column(Integer, primary_key=True)
    server_id = Column(Integer, ForeignKey("servers.id"), nullable=False)
    server_key = Column(String(96), index=True)  # denormalised key for reads
    player_name = Column(String(36), nullable=False)
    player_uuid = Column(String(64), index=True, default="")
    flag_type = Column(String(64), nullable=False)  # e.g. "killaura", "fly"
    level = Column(String(16), default="info")  # info | warning | critical
    detail = Column(Text, default="")
    position = Column(String(96), default="")  # "x,y,z,world"
    created_at = Column(DateTime(timezone=True), default=_now)


class Ban(Base):
    """A ban flag with attached evidence."""

    __tablename__ = "bans"

    id = Column(Integer, primary_key=True)
    server_id = Column(Integer, ForeignKey("servers.id"), nullable=False)
    player_name = Column(String(36), nullable=False)
    player_uuid = Column(String(64), index=True, default="")
    reason = Column(String(255), default="")
    evidence = Column(Text, default="")  # JSON blob of evidence snapshots
    status = Column(String(16), default="active")  # active | appealed | expired
    created_at = Column(DateTime(timezone=True), default=_now)
    expires_at = Column(DateTime(timezone=True), nullable=True)