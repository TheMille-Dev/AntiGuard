"""Shared helpers: API-key auth and server resolution."""
from fastapi import Depends, Header, HTTPException, status
from sqlalchemy.orm import Session

from ..database import get_db
from ..models import Server


def get_server_from_key(
    authorization: str = Header(default=""),
    db: Session = Depends(get_db),
) -> Server:
    """Resolve a Server from the `Authorization: Bearer <api_key>` header.

    Keeps every agent call scoped to its own server (and thus its plan).
    """
    auth = authorization.strip()
    if not auth.lower().startswith("bearer "):
        raise HTTPException(
            status_code=status.HTTP_401_UNAUTHORIZED,
            detail="Missing 'Authorization: Bearer <api_key>' header",
        )
    key = auth.split(" ", 1)[1].strip()
    server = db.query(Server).filter(Server.api_key == key).first()
    if not server:
        raise HTTPException(
            status_code=status.HTTP_401_UNAUTHORIZED,
            detail="Invalid API key",
        )
    return server