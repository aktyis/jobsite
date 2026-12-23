#!/usr/bin/env bash
# Smoke BC-03 document-language. BC-03 exposes no upload endpoint (package §12: uploads go through
# owner modules, BC-04 POST /api/v1/job-seekers/me/resume). Until BC-04 is deployed the happy path
# is the CV upload policy read; replace with a PDF upload + metadata read when BC-04 lands.
set -euo pipefail
B="${BASE_URL:-http://localhost:8080}/api/v1"
body="$(curl -sS -w '\n%{http_code}' "$B/document-upload-policies/CV")"
code="${body##*$'\n'}"; json="${body%$'\n'*}"
echo "GET /document-upload-policies/CV -> $code"
[ "$code" = 200 ]
echo "$json" | python3 -I -c 'import sys,json; d=json.load(sys.stdin); assert d["purpose"]=="CV" and "application/pdf" in d["allowedContentTypes"], d; print("CV accepts PDF, max", d["maxSizeBytes"])'
code="$(curl -sS -o /dev/null -w '%{http_code}' "$B/document-upload-policies")"
echo "GET /document-upload-policies -> $code"
[ "$code" = 200 ]
