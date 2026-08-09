# AntiGuard — Anti-Cheat for Minecraft / SMP Servers

A **fully self-contained, single-jar anti-cheat plugin** for Paper/Purpur.
Drop one jar into `plugins/` and you get: real detection (Fly, Speed, Reach,
NoSwing), an embedded SQLite database for every flag/ban/kick, and an
embedded web dashboard + REST API to configure and monitor live. No external
services required.

> **Status: MVP verified.** Detection was proven live against a real Paper
> 1.20.4 server. Everything is developed and committed locally — push to
> GitHub happens once the account is restored.

## What it does

- **Detection engine** — physics-based checks with research-backed, low-false-positive defaults.
- **Embedded database** — SQLite (`plugins/AntiGuard/data.db`), persists flags/bans/kicks across restarts.
- **Embedded web UI + API** — dashboard at `http://127.0.0.1:8080/`, live config + data views.

## Repo layout

```
antiguard-cloud/
├── plugin/                # the self-contained Bukkit jar
│   ├── src/main/java/io/antiguard/
│   │   ├── check/         # Fly, Speed, Reach, NoSwing + manager
│   │   ├── db/            # SQLite storage (flags/bans/kicks/settings)
│   │   ├── web/           # embedded HTTP dashboard + REST API
│   │   └── action/        # VL counting + auto-kick/ban
│   └── src/main/resources/ (config.yml, web/index.html)
├── server/                # (legacy) standalone FastAPI + SQLite reporting API
├── agent/                 # (legacy) standalone Python reporter
├── docs/plugin-install.md # install, config, REST API reference
├── release/AntiGuard-0.1.0.jar  # ready-to-install jar
└── scripts/               # API seed/test helpers
```

> **Note:** the `server/` and `agent/` directories are the earlier
> client-server design. The plugin is now fully self-contained (SQLite + web
> UI inside the jar), so those are kept as reference only.

## Quick start

```bash
cp release/AntiGuard-0.1.0.jar /path/to/server/plugins/
# restart server, then open http://127.0.0.1:8080/
```

Full docs: `docs/plugin-install.md`.

## Build the plugin

```bash
cd plugin && mvn -B package    # JDK 17+ & Maven; produces target/AntiGuard.jar
```

## License

MIT. See `LICENSE`.