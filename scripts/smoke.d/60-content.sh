#!/usr/bin/env bash
# Smoke BC-06 content on its default stub reader (bundled seed content, no Strapi / HTTP CMS;
# questions.md P3-KERNEL-NONTX-QUERY): guest GET /help-articles and /news-articles -> 200 JSON.
set -euo pipefail
B="${BASE_URL:-http://localhost:8080}/api/v1"
for p in help-articles news-articles; do
  body="$(curl -sS -w '\n%{http_code}' -H 'Accept-Language: en' "$B/$p")"
  code="${body##*$'\n'}"; json="${body%$'\n'*}"
  echo "GET /$p -> $code"
  [ "$code" = 200 ]
  echo "$json" | python3 -I -c 'import sys,json; d=json.load(sys.stdin); print("body keys:", sorted(d) if isinstance(d, dict) else "list of %d" % len(d))'
done
