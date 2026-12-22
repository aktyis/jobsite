#!/usr/bin/env bash
# Smoke BC-06 content on its default stub reader (bundled seed content, no Strapi / HTTP CMS;
# questions.md P3-KERNEL-NONTX-QUERY): guest GET /help-articles and /news-articles -> 200 with
# seeded items, then GET /help-articles/{slug} of the first listed article -> 200.
set -euo pipefail
B="${BASE_URL:-http://localhost:8080}/api/v1"
slug=""
for p in help-articles news-articles; do
  body="$(curl -sS -w '\n%{http_code}' -H 'Accept-Language: en' "$B/$p")"
  code="${body##*$'\n'}"; json="${body%$'\n'*}"
  echo "GET /$p -> $code"
  [ "$code" = 200 ]
  s="$(echo "$json" | python3 -I -c 'import sys,json; d=json.load(sys.stdin); assert d["items"], d; print(d["items"][0].get("slug") or "", end=""); print(" items:", d["totalItems"], file=sys.stderr)')"
  [ "$p" = help-articles ] && slug="$s"
done
[ -n "$slug" ] || { echo "first help article has no slug"; exit 1; }
code="$(curl -sS -o /dev/null -w '%{http_code}' -H 'Accept-Language: en' "$B/help-articles/$slug")"
echo "GET /help-articles/$slug -> $code"
[ "$code" = 200 ]
