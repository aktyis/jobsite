#!/usr/bin/env bash
# Smoke: every built module schema is migrated (Flyway history present, no failed row).
set -euo pipefail
ROOT="$(cd "$(dirname "$0")/../.." && pwd)"
cd "$ROOT"
# Built modules: BC-01 identity_access, BC-02 taxonomy, BC-03 document_language, BC-04
# job_seeker_profile, BC-05 employer, BC-06 content, BC-07 job_posting, BC-08 partner_integration, BC-09 cv_job_analysis, BC-10 activity_tracking, BC-11 matching, BC-13 application_tracking, BC-12 job_discovery, BC-14 back_office, BC-15 notification. Add the schema of every module a wave adds.
for schema in ${SMOKE_SCHEMAS:-identity_access taxonomy document_language job_seeker_profile employer content job_posting partner_integration cv_job_analysis activity_tracking matching application_tracking job_discovery back_office notification}; do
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
