"""Ban-list management with evidence."""
import json
from datetime import datetime, timezone

from fastapi import APIRouter, Depends, status
from sqlalchemy.orm import Session

from ..database import get_db
from ..models import Ban
from ..schemas import BanIn, BanOut, Message
from .deps import get_server_from_key

router = APIRouter(prefix="/bans", tags=["bans"])


@router.post("", response_model=BanOut, status_code=status.HTTP_201_CREATED)
def create_ban(
    payload: BanIn,
    server=Depends(get_server_from_key),
    db: Session = Depends(get_db),
):
    ban = Ban(
        server_id=server.id,
        player_name=payload.player_name,
        player_uuid=payload.player_uuid,
        reason=payload.reason,
        evidence=payload.evidence,
        status=payload.status,
    )
    db.add(ban)
    db.commit()
    db.refresh(ban)
    return ban


@router.get("", response_model=list[BanOut])
def list_bans(
    server=Depends(get_server_from_key),
    db: Session = Depends(get_db),
    status_filter: str = "all",
):
    q = db.query(Ban).filter(Ban.server_id == server.id)
    if status_filter != "all":
        q = q.filter(Ban.status == status_filter)
    return q.order_by(Ban.created_at.desc()).all()


@router.patch("/{ban_id}", response_model=BanOut)
def update_ban(
    ban_id: int,
    payload: BanIn,
    server=Depends(get_server_from_key),
    db: Session = Depends(get_db),
):
    ban = (
        db.query(Ban)
        .filter(Ban.id == ban_id, Ban.server_id == server.id)
        .first()
    )
    if not ban:
        return None
    for field, value in payload.model_dump().items():
        setattr(ban, field, value)
    db.commit()
    db.refresh(ban)
    return ban


@router.delete("/{ban_id}", response_model=Message)
def delete_ban(
    ban_id: int,
    server=Depends(get_server_from_key),
    db: Session = Depends(get_db),
):
    ban = (
        db.query(Ban)
        .filter(Ban.id == ban_id, Ban.server_id == server.id)
        .first()
    )
    if not ban:
        return Message(detail="not found")
    db.delete(ban)
    db.commit()
    return Message(detail="deleted")


@router.post("/{ban_id}/evidence", response_model=Message)
def append_evidence(
    ban_id: int,
    payload: dict,
    server=Depends(get_server_from_key),
    db: Session = Depends(get_db),
):
    """Append an evidence snapshot to a ban (stored as JSON lines)."""
    ban = (
        db.query(Ban)
        .filter(Ban.id == ban_id, Ban.server_id == server.id)
        .first()
    )
    if not ban:
        return Message(detail="not found")

    snapshots = []
    if ban.evidence:
        try:
            snapshots = json.loads(ban.evidence)
        except json.JSONDecodeError:
            snapshots = []
    snapshot = {"at": datetime.now(timezone.utc).isoformat(), "data": payload}
    snapshots.append(snapshot)
    ban.evidence = json.dumps(snapshots)
    db.commit()
    return Message(detail="evidence appended")