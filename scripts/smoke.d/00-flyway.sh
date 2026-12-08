#!/usr/bin/env bash
# Smoke: every built module schema is migrated (Flyway history present, no failed row).
set -euo pipefail
ROOT="$(cd "$(dirname "$0")/../.." && pwd)"
cd "$ROOT"
for schema in ${SMOKE_SCHEMAS:-identity_access taxonomy document_language}; do
  out="$(docker compose exec -T postgres psql -U jobsite -d jobsite -Atc \
    "select count(*) filter (where success), count(*) filter (where not success), max(version) from $schema.flyway_schema_history")"
  IFS='|' read -r ok bad ver <<<"$out"
  echo "flyway $schema: $ok applied, $bad failed, version $ver"
  [ "${ok:-0}" -gt 0 ] && [ "${bad:-1}" -eq 0 ]
  # kernel tables (outbox/inbox) live in each module schema (Foundations §7.4)
  n="$(docker compose exec -T postgres psql -U jobsite -d jobsite -Atc \
    "select count(*) from information_schema.tables where table_schema='$schema' and table_name in ('outbox','inbox')")"
  echo "kernel tables in $schema: $n/2"
  [ "$n" -eq 2 ]
done
