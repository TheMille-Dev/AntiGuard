#!/usr/bin/env bash
# Full smoke test of the AntiGuard API against a running instance.
# Assumes: a server is already seeded and ANTIGUARD_KEY is set.
# Usage: bash scripts/test.sh [base_url]
set -euo pipefail
BASE="${1:-http://localhost:8000}"
KEY="${ANTIGUARD_KEY:-}"

if [[ -z "$KEY" ]]; then
  echo "error: ANTIGUARD_KEY not set. Run scripts/seed.sh first." >&2
  exit 1
fi
AUTH="Authorization: Bearer $KEY"
CT="Content-Type: application/json"

echo "1) Health root:"
curl -sS "$BASE/"

echo; echo "2) Report an event (killaura):"
curl -sS -X POST "$BASE/events" -H "$AUTH" -H "$CT" \
  -d '{"player_name":"Notch","player_uuid":"069a79f4-44e9-4726-a5be-fca90e38aaf5","flag_type":"killaura","level":"critical","detail":"angle snap 47.2deg","position":"10,64,10,world"}'

echo; echo "3) Report a fly event:"
curl -sS -X POST "$BASE/events" -H "$AUTH" -H "$CT" \
  -d '{"player_name":"Steve","flag_type":"fly","level":"warning","detail":"vertical speed 0.61","position":"-5,100,3,world"}'

echo; echo "4) Create a ban:"
BAN=$(curl -sS -X POST "$BASE/bans" -H "$AUTH" -H "$CT" \
  -d '{"player_name":"Notch","player_uuid":"069a79f4-44e9-4726-a5be-fca90e38aaf5","reason":"Confirmed killaura","status":"active"}')
echo "$BAN"

BAN_ID=$(echo "$BAN" | python3 -c "import sys,json;print(json.load(sys.stdin)['id'])")

echo; echo "5) Append evidence to ban #$BAN_ID:"
curl -sS -X POST "$BASE/bans/$BAN_ID/evidence" -H "$AUTH" -H "$CT" \
  -d '{"snapshot":{"loc":"10,64,10","held":"iron_sword","packet_rate":421}}'

echo; echo "6) List bans:"
curl -sS "$BASE/bans" -H "$AUTH"

echo; echo "7) List events:"
curl -sS "$BASE/events?limit=10" -H "$AUTH"

echo; echo "8) Unauthorized (no key -> expect 401):"
curl -sS -o /dev/null -w "HTTP %{http_code}\n" "$BASE/events"

echo; echo "SMOKE TEST DONE"