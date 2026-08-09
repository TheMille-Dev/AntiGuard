"""Server registration + API-key rollover (for onboarding & billing tiering)."""
from fastapi import APIRouter, Depends, status
from sqlalchemy.orm import Session

from ..database import get_db
from ..models import Server
from ..schemas import Message, ServerIn, ServerOut
from .deps import get_server_from_key

router = APIRouter(prefix="/servers", tags=["servers"])


@router.post("", response_model=ServerOut, status_code=status.HTTP_201_CREATED)
def register_server(payload: ServerIn, db: Session = Depends(get_db)):
    """Register a new server and mint its API key (shown once)."""
    server = Server(
        name=payload.name,
        owner_email=payload.owner_email,
        plan=payload.plan,
        max_players=payload.max_players,
    )
    db.add(server)
    db.commit()
    db.refresh(server)
    return server


@router.get("/me", response_model=ServerOut)
def me(server=Depends(get_server_from_key)):
    return server


@router.post("/me/rotate-key", response_model=ServerOut)
def rotate_key(
    server=Depends(get_server_from_key),
    db: Session = Depends(get_db),
):
    """Invalidate the current key by minting a fresh one (e.g. leak response)."""
    server.api_key = Server.__table__.c.api_key.default.arg("ag_live")
    db.commit()
    db.refresh(server)
    return server


@router.post("/me/plan", response_model=ServerOut)
def set_plan(
    plan: str,
    server=Depends(get_server_from_key),
    db: Session = Depends(get_db),
):
    """Move a server between free/pro/enterprise tiers."""
    server.plan = plan
    db.commit()
    db.refresh(server)
    return server