# AntiGuard Bukkit — Install & Configure

**AntiGuard is a fully self-contained, single-jar anti-cheat** for Paper/Purpur
1.20.x (Java 17). One drop-in jar includes:

- **Detection engine** — Fly, Speed, Reach, NoSwing checks
- **Embedded SQLite database** — saves every flag, ban and kick
  (`plugins/AntiGuard/data.db`, survives restarts)
- **Embedded web dashboard + REST API** — configure detection live, view flags/bans/kicks
- No external API service, no database server, no extra dependencies.

## 1. Install (takes 30 seconds)

1. Copy the jar into your server's `plugins/` folder:
   ```bash
   cp release/AntiGuard-0.1.0.jar /path/to/server/plugins/
   ```
2. Restart the server. You'll see:
   ```
   [AntiGuard] SQLite database ready (plugins/AntiGuard/data.db)
   [AntiGuard] AntiGuard web UI listening on http://127.0.0.1:8080
   ```
3. Open the dashboard: **http://127.0.0.1:8080/**
   - Stats (flags/bans/kicks), live flags table, bans, kicks
   - Live detection sliders — change values and hit **Save**, they persist
     to the SQLite DB immediately (no restart).

## 2. Configuration

`plugins/AntiGuard/config.yml` holds structure + defaults:

```yaml
web:
  enabled: true
  host: "127.0.0.1"     # keep loopback unless you add a reverse proxy / firewall
  port: 8080
  token: ""             # optional: set to require X-Api-Token on config writes
detection:
  vl-to-flag: 10        # violations before a flag is confirmed & recorded
  fly:  { max-up-velocity: 0.85, max-sustained-up: 3.0 }
  speed:{ excess-margin: 1.2 }
  reach:{ max-reach: 3.2 }
  noswing:{ enabled: true }
actions:
  auto-ban-after-flags: 5   # 0 = never auto-punish
  auto-action: "kick"       # kick | ban
  reason: "Cheating is not allowed (%check%)"
```

The web UI changes take precedence over `config.yml` (persisted in the DB
`settings` table). Reloading `config.yml` does not wipe web-UI overrides.

## 3. Detection research-backed defaults

Values were chosen to match proven, field-tested anti-cheats while keeping
false positives low:

| Check | Value | Source / rationale |
|-------|-------|--------------------|
| Reach | 3.2 blocks (vanilla = 3.0) | Hydro 3.001, ReducedX 3.2 — tolerance above vanilla |
| Fly up-velocity | 0.85 b/t (jump ≈ 0.42) | jump velocity bound + Vulcan-style headroom |
| Speed excess margin | 1.2 b/s | speed-pot effect scaling + sprint accounting (AzAntiCheat/IceLater) |
| VL→flag | 10 | IceLater threshold system; Vulcan raises to 25 on elytra servers |
| VL decay | 1/min sweep | Vulcan decay = 5/s; brief spikes must not accumulate |
| Auto-punish | 5 flags / 120s window | Grim-style window + IceLater ban-threshold |

### False-positive exemptions built in
- Creative / spectator / flying / gliding (elytra) / vehicles / swim / lava
- Speed scaled by the player's active Speed potion + Jump Boost headroom
- Reach excludes projectiles, creative mode, and uses hitbox radius

To tune further, use the dashboard sliders (raise `vl-to-flag` or `reachMax`
if a legit player gets flagged) and test with a second account.

## 4. Admin commands

| Command | Effect |
|---------|--------|
| `/antiguard info` | show status |
| `/antiguard reload` | reload `config.yml` |
| `/antiguard alerts` | show alert status |

Alerts go to players with `antiguard.alerts` (OP by default). Permissions:
`antiguard.admin` (commands), `antiguard.alerts` (alerts).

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

Tested against a real Paper 1.20.4 build locally:
- Plugin loads cleanly; SQLite DB created; web UI on :8080
- A headless test client was driven to replicate a **real fly hack** (smooth
  +0.90 b/t ascent, above the 0.85 threshold). The plugin recorded live
  `Fly` flags to the DB, visible in `/api/flags` and the dashboard.

## Rebuilding from source

```bash
cd plugin
mvn -B package        # needs JDK 17+ and Maven
# -> target/AntiGuard.jar (13MB, SQLite shaded in)
```
