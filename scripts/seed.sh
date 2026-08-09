#!/usr/bin/env bash
# Seed: register a demo server and print its API key.
# Usage: bash scripts/seed.sh [base_url]
set -euo pipefail
BASE="${1:-http://localhost:8000}"

echo "== Registering demo server =="
RESP=$(curl -sS -X POST "$BASE/servers" \
  -H "Content-Type: application/json" \
  -d '{"name":"Mellan SMP","owner_email":"admin@milanruettgers.de","plan":"free","max_players":100}')
echo "$RESP" | python3 -m json.tool

KEY=$(echo "$RESP" | python3 -c "import sys,json;print(json.load(sys.stdin)['api_key'])")
echo
echo "== API key =="
echo "$KEY"
echo "Save it:  export ANTIGUARD_KEY=$KEY"
echo "export ANTIGUARD_KEY=$KEY" > /tmp/antiguard_key.env