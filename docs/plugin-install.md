# AntiGuard Bukkit — Install & Configure

**AntiGuard is a fully self-contained, single-jar anti-cheat** for Paper/Purpur
1.20.x (Java 17). One drop-in jar includes:

- **Detection engine** — Fly, Speed, Reach, NoSwing, KillAura, AutoClick, NoFall, FastBreak
- **Plugs into the LuckPerms database** — flags/bans/kicks are stored as
  `antiguard_*` tables inside the same database LuckPerms uses (no new DB).
- **Embedded web dashboard + REST API** — configure detection live, view flags/bans/kicks
- No external API service, no database server, no extra dependencies.

## 1. Install (takes 30 seconds)

1. Copy the jar into your server's `plugins/` folder:
   ```bash
   cp release/AntiGuard-0.1.0.jar /path/to/server/plugins/
   ```
2. Restart the server. AntiGuard reads LuckPerms' config automatically:
   ```
   [AntiGuard] AntiGuard plugged into LuckPerms database: SQLITE
   [AntiGuard] AntiGuard web UI listening on http://127.0.0.1:8080
   ```
3. Open the dashboard: **http://127.0.0.1:8080/**
   - Stats (flags/bans/kicks), live flags table, bans, kicks
   - Live detection sliders — change values and hit **Save**, they persist
     to the database immediately (no restart).

## 2. Database: plugs into LuckPerms

By default (`database.type: auto`) AntiGuard opens the **same database
LuckPerms uses** — it reads `plugins/LuckPerms/config.yml`, detects
`storage-method` (h2 / sqlite / mysql / mariadb / postgresql), and connects
to that backend with the same credentials. It only adds its own tables under
a prefix so it never touches LuckPerms' data:

```
luckperms_user_permissions   <-- LuckPerms' own tables
luckperms_groups
antiguard_flags              <-- AntiGuard's tables (same DB)
antiguard_bans
antiguard_kicks
antiguard_settings
```

To point it elsewhere instead, edit `plugins/AntiGuard/config.yml`:

```yaml
database:
  type: "auto"          # auto | sqlite | h2 | mysql | mariadb | postgresql
  table-prefix: "antiguard_"
  host: "localhost"     # for remote backends
  database: "minecraft"
  username: "root"
  password: ""
  file: ""              # e.g. plugins/AntiGuard/data.db for type: sqlite
```

If no LuckPerms config is found (or it's a file-type AntiGuard can't
reuse safely), AntiGuard falls back to its own bundled SQLite file — so it
never fails to start.

## 3. Detection

Backed by researched, field-tested methods:

| Check | Signal | Method |
|-------|--------|--------|
| Fly | impossible upward velocity | jump bound + Vulcan headroom |
| Speed | horizontal b/s over effect-scaled max | IceLater / AzAntiCheat |
| Reach | melee hits beyond 3.2 blocks | Hydro 3.001 / ReducedX 3.2 |
| KillAura | hits far from crosshair + multi-target rate | rotation/angle analysis (ReducedX/MX) |
| AutoClick | high CPS *and* stable intervals | CPS are not enough alone — check interval stddev (FairPlay) |
| NoSwing | hits with no arm animation | animation packet tracking |
| NoFall | big fall, no fall damage | fall-distance vs damage comparison |
| FastBreak | block breaks implausibly fast | dig-start → break time window |

Enable/disable each check from `config.yml` under `detection.*` or via the
dashboard. Defaults are conservative to avoid false positives; raise
`vl-to-flag` or per-check tolerances if a legit player gets flagged.

## 4. Admin commands

| Command | Effect |
|---------|--------|
| `/antiguard info` | show DB backend, checks, web UI URL |
| `/antiguard reload` | reload `config.yml` |
| `/antiguard alerts` | show alert status |

Permissions: `antiguard.admin` (commands), `antiguard.alerts` (alerts).

## 5. REST API

| Method | Path | Description |
|--------|------|-------------|
| GET | `/api/stats` | flag/ban/kick counts |
| GET | `/api/flags?limit=&player=&check=` | recorded flags |
| GET | `/api/bans?status=` | bans |
| GET | `/api/kicks?limit=` | kicks |
| GET | `/api/config` | current live config |
| POST | `/api/config` | update detection values (JSON) |
| POST | `/api/bans/{id}/status` | lift/appeal a ban |

Write operations require `X-Api-Token: <web.token>` if `web.token` is set.

## 6. Verification (this build was tested)

Tested against a real Paper 1.20.4 + LuckPerms (SQLite) locally:
- AntiGuard detected LuckPerms' DB and created `antiguard_*` tables inside it.
- A headless client driving a real fly hack (smooth +0.90 b/t ascent) was
  flagged live; the flag persisted into LuckPerms' SQLite file and appeared
  in `/api/flags`.

## Rebuilding from source

```bash
cd plugin
mvn -B package        # needs JDK 17+ and Maven
# -> target/AntiGuard.jar (22MB, DB drivers + SQLite shaded in)
```
