#!/usr/bin/env python3
"""Reference AntiGuard agent: report cheat flags to the central API.

Minimal, stdlib-only (no third-party deps). Reads config from env.

Usage:
    export ANTIGUARD_URL=http://localhost:8000
    export ANTIGUARD_KEY=ag_live_<key>
    python3 reference.py --flag-type killaura --player Notch \
        --detail "angle snap 47.2deg" --level critical

Exit codes: 0 = reported, 1 = config error, 2 = HTTP/report error.
"""
import argparse
import json
import os
import sys
import urllib.error
import urllib.request


def _env(name: str, required: bool = True) -> str:
    val = os.environ.get(name, "")
    if required and not val:
        print(f"error: missing env {name}", file=sys.stderr)
        sys.exit(1)
    return val


def post(base: str, key: str, path: str, payload: dict) -> dict:
    url = base.rstrip("/") + path
    data = json.dumps(payload).encode("utf-8")
    req = urllib.request.Request(
        url,
        data=data,
        headers={
            "Content-Type": "application/json",
            "Authorization": f"Bearer {key}",
        },
        method="POST",
    )
    try:
        with urllib.request.urlopen(req, timeout=10) as resp:
            body = resp.read().decode("utf-8")
            return {"status": resp.status, "body": json.loads(body) if body else {}}
    except urllib.error.HTTPError as e:
        return {"status": e.code, "body": e.read().decode("utf-8", "replace")}
    except urllib.error.URLError as e:
        return {"status": 0, "body": {"error": str(e.reason)}}


def main() -> int:
    parser = argparse.ArgumentParser(description="Report a cheat flag to AntiGuard.")
    parser.add_argument("--flag-type", required=True)
    parser.add_argument("--player", required=True)
    parser.add_argument("--player-uuid", default="")
    parser.add_argument("--level", default="info", choices=["info", "warning", "critical"])
    parser.add_argument("--detail", default="")
    parser.add_argument("--position", default="")
    args = parser.parse_args()

    base = _env("ANTIGUARD_URL")
    key = _env("ANTIGUARD_KEY")

    payload = {
        "player_name": args.player,
        "player_uuid": args.player_uuid,
        "flag_type": args.flag_type,
        "level": args.level,
        "detail": args.detail,
        "position": args.position,
    }
    result = post(base, key, "/events", payload)
    if result["status"] not in (200, 201):
        print(f"report failed: HTTP {result['status']} -> {result['body']}", file=sys.stderr)
        return 2
    print(f"reported {payload['flag_type']} for {payload['player_name']}: HTTP {result['status']}")
    return 0


if __name__ == "__main__":
    sys.exit(main())