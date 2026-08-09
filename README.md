# AntiGuard — Anti-Cheat Cloud for Minecraft / SMP Servers

Central, cloud-managed anti-cheat reporting for Minecraft/SMP servers.
Server admins deploy a lightweight **agent**; cheat events, evidence and
ban flags stream to a central **dashboard** — no self-hosted panel to
maintain on each box.

> **Status: MVP scaffolding.** Everything is developed and committed
> locally. Push to GitHub happens once the account is restored.

## What it does

- **Agent** (per Minecraft server) reports cheat flags, evidence snapshots
  and player positions to the central API.
- **Central API** (FastAPI + SQLite) ingests events, dedupes them, and
  stores ban flags with evidence.
- **Dashboard** shows per-server ban lists, live flags and evidence.
- **API keys** scope each server so tier/pricing can be applied per box.

## Repo layout

```
antiguard-cloud/
├── server/          # central API + dashboard (FastAPI + SQLite)
│   └── app/
│       ├── main.py          # FastAPI app, routers
│       ├── models.py        # SQLAlchemy models
│       ├── schemas.py       # Pydantic request/response schemas
│       ├── database.py      # engine + session + init
│       └── routers/
│           ├── events.py    # agent event ingestion
│           ├── bans.py      # ban-list CRUD + evidence
│           └── api_keys.py  # server API-key management
├── agent/          # per-server reporting agent (spec + reference impl)
├── docs/           # architecture, protocol, pricing notes
└── scripts/        # dev/ops helpers (run, test, seed)
```

## Quick start (locally)

```bash
cd server
python3 -m venv .venv && source .venv/bin/activate
pip install -r requirements.txt
uvicorn app.main:app --reload --port 8000
```

Interactive docs at `http://localhost:8000/docs`.

## License

MIT (class name/purpose may change later). See `LICENSE`.