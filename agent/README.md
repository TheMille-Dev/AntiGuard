# AntiGuard Agent — per-server reporting client

The agent runs on each Minecraft/SMP server and pushes cheat flags and
ban evidence to the central AntiGuard API. This keeps any reporting logic
off the central service (agents can be updated independently of the panel).

## Protocol

`base_url` is the central API origin (prod: `https://api.antiguard.io`).
Callers send the server's API key in the header:

```
Authorization: Bearer ag_live_<key>
```

### POST /events
Body (JSON): `player_name`, `player_uuid`, `flag_type`, `level`,
`detail`, `position`.

### GET /bans   |   POST /bans   |   PATCH /bans/{id}   |   DELETE /bans/{id}

### POST /bans/{id}/evidence
Evidence snapshots (inventory, metrics, replay frame) as a JSON object.

## Reference agent (Python)

A minimal `urllib`-based reporter (no third-party deps) is included at
`agent/reference.py`. It reads config from env and can POST a flag:

```bash
export ANTIGUARD_URL=http://localhost:8000
export ANTIGUARD_KEY=ag_live_<key-you-minted>
python3 agent/reference.py --flag-type killaura --player Notch --detail "angle snap 47.2deg"
```

## Plugin implementations (future)

Because we run Purpur/BedWars1058, the first-class agent is a **Bukkit**
plugin (`antiguard-bukkit`) that listens to your existing anti-cheat
(Vulcan, etc.) events and forwards flags + evidence. A BepInEx/MC Java
variant can reuse the same HTTP protocol.

## Reliability requirements for the agent

- **Queue + retry:** buffer flags; retry on 5xx/network errors with
  exponential backoff. Never drop evidence on a blip.
- **Rate-aware:** respect 429 responses, back off accordingly.
- **Fire-and-forget:** never block the game thread; send async.
- **Key rotation:** if the server returns 401, pause and alert the owner
  (key may have been rotated after a leak).
- **Minimal footprint:** batch events into one HTTP call when possible.