"""AntiGuard central API entrypoint."""
from contextlib import asynccontextmanager
from pathlib import Path

from fastapi import FastAPI
from fastapi.staticfiles import StaticFiles

from .database import init_db
from .routers import bans, events, servers

STATIC_DIR = Path(__file__).parent / "static"


@asynccontextmanager
async def lifespan(app: FastAPI):
    init_db()
    yield


app = FastAPI(
    title="AntiGuard API",
    version="0.1.0",
    description="Central anti-cheat reporting for Minecraft/SMP servers.",
    lifespan=lifespan,
)

app.include_router(events.router)
app.include_router(bans.router)
app.include_router(servers.router)
app.mount("/static", StaticFiles(directory=STATIC_DIR), name="static")


@app.get("/", tags=["meta"])
def root():
    return {
        "service": "AntiGuard API",
        "version": app.version,
        "status": "ok",
        "dashboard": "/static/index.html",
    }