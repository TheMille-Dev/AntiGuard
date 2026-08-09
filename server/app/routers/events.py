"""Agent event ingestion."""
from fastapi import APIRouter, Depends, status
from sqlalchemy.orm import Session

from ..database import get_db
from ..models import Event
from ..schemas import EventIn, EventOut, Message
from .deps import get_server_from_key

router = APIRouter(prefix="/events", tags=["events"])


@router.post("", response_model=EventOut, status_code=status.HTTP_201_CREATED)
def report_event(
    payload: EventIn,
    server=Depends(get_server_from_key),
    db: Session = Depends(get_db),
):
    """Store one cheat flag from an agent."""
    event = Event(
        server_id=server.id,
        server_key=server.api_key,
        player_name=payload.player_name,
        player_uuid=payload.player_uuid,
        flag_type=payload.flag_type,
        level=payload.level,
        detail=payload.detail,
        position=payload.position,
    )
    db.add(event)
    db.commit()
    db.refresh(event)
    return event


@router.get("", response_model=list[EventOut])
def list_events(
    server=Depends(get_server_from_key),
    db: Session = Depends(get_db),
    limit: int = 100,
):
    """List recent events for the authenticated server."""
    return (
        db.query(Event)
        .filter(Event.server_id == server.id)
        .order_by(Event.created_at.desc())
        .limit(min(limit, 500))
        .all()
    )


@router.delete("/{event_id}", response_model=Message)
def delete_event(
    event_id: int,
    server=Depends(get_server_from_key),
    db: Session = Depends(get_db),
):
    event = (
        db.query(Event)
        .filter(Event.id == event_id, Event.server_id == server.id)
        .first()
    )
    if not event:
        return Message(detail="not found")
    db.delete(event)
    db.commit()
    return Message(detail="deleted")