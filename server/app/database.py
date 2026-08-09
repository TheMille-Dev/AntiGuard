"""Database engine, session and bootstrap helpers."""
from pathlib import Path

from sqlalchemy import create_engine
from sqlalchemy.orm import declarative_base, sessionmaker

# Keep the DB out of git (see .gitignore). Resolve relative to project root.
BASE_DIR = Path(__file__).resolve().parents[2]  # .../server
DATA_DIR = BASE_DIR / "data"
DATA_DIR.mkdir(parents=True, exist_ok=True)

DATABASE_URL = f"sqlite:///{DATA_DIR / 'antiguard.db'}"

engine = create_engine(
    DATABASE_URL,
    connect_args={"check_same_thread": False},  # dev only; fine for SQLite
)
SessionLocal = sessionmaker(bind=engine, autoflush=False, autocommit=False)
Base = declarative_base()


def get_db():
    """FastAPI dependency yielding a scoped DB session."""
    db = SessionLocal()
    try:
        yield db
    finally:
        db.close()


def init_db() -> None:
    """Create all tables. Call once at app startup."""
    from . import models  # noqa: F401  (register models on Base)

    Base.metadata.create_all(bind=engine)