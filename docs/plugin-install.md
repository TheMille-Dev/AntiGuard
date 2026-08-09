# AntiGuard Bukkit Agent — Install & Configure

Cloud-managed anti-cheat agent for Paper/Purpur 1.20.x (Java 17).
Detects Fly, Speed, Reach, NoSwing locally and reports flags to the
central AntiGuard API, with optional auto-kick/ban.

## 1. Install the plugin

1. Copy `release/AntiGuard-0.1.0.jar` into your server's `plugins/` folder:
   ```bash
   cp release/AntiGuard-0.1.0.jar /path/to/server/plugins/
   ```
2. Start (or restart) the server. First run creates `plugins/AntiGuard/config.yml`.
3. Check it loaded:
   ```
   [AntiGuard] AntiGuard agent enabled. API: ...
   ```
   If the line instead reads `API: (offline)`, don't worry — it still detects
   and alerts locally, it just isn't reporting to the API yet.

## 2. Point it at your AntiGuard API

Edit `plugins/AntiGuard/config.yml`:

```yaml
api:
  url: "http://YOUR_API_HOST:8000"   # central API base URL
  key: "ag_live_YOUR_SERVER_KEY"    # mint one via POST /servers on the API
```

Then run `/antiguard reload`, or restart.

### Mint a server key (on the API machine)
```bash
curl -X POST http://localhost:8000/servers \
  -H "Content-Type: application/json" \
  -d '{"name":"BedWars Alpha","owner_email":"admin@milanruettgers.de","plan":"free","max_players":100}'
# -> copy the "api_key" field into config.yml
```
Verify reporting end-to-end:
```bash
curl http://localhost:8000/events -H "Authorization: Bearer ag_live_YOUR_KEY"
```
You should see flagged events appear. They also show in the dashboard at
`/static/index.html`.

## 3. Verify checks fire (self-test)

To confirm the plugin is actually detecting, temporarily lower the threshold
and try a vanilla cheat:
- Set `detection.vl-to-flag: 3` and `actions.auto-ban-after-flags: 0`,
- Toggle yourself into **fly** with `/gamemode creative` is skipped — instead
  use a known-false upward velocity: stand on a piston / slime launcher and
  observe a `Fly` alert, or ask a friend to sprint-hack.

Real cheats it catches: fly (up-velocity & sustained climb), speed
(horizontal b/s over the effect-scaled limit), reach (melee hits > 3.2
blocks), no-swing (hits with no arm animation).

## 4. Admin commands

| Command | Effect |
|---------|--------|
| `/antiguard info` | show API + enabled checks |
| `/antiguard reload` | reload `config.yml` |
| `/antiguard alerts` | show alert status |

Alerts go to players with `antiguard.alerts` (OP by default). Permissions:
- `antiguard.admin` — commands
- `antiguard.alerts` — receive alerts

## Tuning (avoid false positives)

- **NoSwing** (`detection.noswing.enabled`) is the most false-positive-prone
  check — disable it if players with range weapons get flagged.
- **Reach** (`detection.reach.max-reach`) — raise above `3.2` if server lag
  causes hits to look long.
- **Fly** (`detection.fly.max-up-velocity`) — slime/piston boosts may exceed
  `0.85`; raise if your map uses those.
- Raise `detection.vl-to-flag` to reduce sensitivity; lower it for stricter
  detection.

## Rebuilding from source

```bash
cd plugin
mvn -B package        # needs JDK 17+ and Maven
# -> target/AntiGuard.jar
```
