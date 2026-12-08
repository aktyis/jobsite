#!/usr/bin/env bash
# Smoke BC-02 taxonomy: public reference list read.
set -euo pipefail
B="${BASE_URL:-http://localhost:8080}/api/v1"
body="$(curl -sS -w '\n%{http_code}' "$B/reference-lists/LANGUAGE_LEVEL")"
code="${body##*$'\n'}"; json="${body%$'\n'*}"
echo "GET /reference-lists/LANGUAGE_LEVEL -> $code"
[ "$code" = 200 ]
echo "$json" | python3 -I -c 'import sys,json; d=json.load(sys.stdin); assert d["key"]=="LANGUAGE_LEVEL" and d["items"], d; print("items:", len(d["items"]))'
