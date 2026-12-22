#!/usr/bin/env bash
# Smoke BC-10 activity-tracking: the four ADMIN reads (stub ADMIN header, docker profile) answer 200
# with the documented shape, a seeker/job request without ADMIN is refused, and the events the
# earlier smoke scripts caused (registrations, published postings) are recorded as activity.
set -euo pipefail
ROOT="$(cd "$(dirname "$0")/../.." && pwd)"
B="${BASE_URL:-http://localhost:8080}/api/v1"
ADMIN="X-Stub-User: 00000000-0000-4000-8000-000000000001;roles=ADMIN;mfa=true"

code_of() { echo "${1##*$'\n'}"; }
json_of() { echo "${1%$'\n'*}"; }
psql_q() { (cd "$ROOT" && docker compose exec -T postgres psql -U jobsite -d jobsite -Atc "$1"); }
from="$(python3 -I -c 'import datetime as d; print((d.datetime.now(d.timezone.utc)-d.timedelta(days=1)).strftime("%Y-%m-%dT%H:%M:%SZ"))')"
to="$(python3 -I -c 'import datetime as d; print((d.datetime.now(d.timezone.utc)+d.timedelta(days=1)).strftime("%Y-%m-%dT%H:%M:%SZ"))')"

get() { curl -sS -w '\n%{http_code}' -H "$ADMIN" "$B/$1"; }

r="$(get activity-retention-rules)"
echo "GET activity-retention-rules -> $(code_of "$r")"; [ "$(code_of "$r")" = 200 ]
json_of "$r" | python3 -I -c 'import sys,json; d=json.load(sys.stdin); assert len(d) > 0, d; print("retention rules:", len(d))'

r="$(get "activity-purge-runs?limit=5")"
echo "GET activity-purge-runs -> $(code_of "$r")"; [ "$(code_of "$r")" = 200 ]
json_of "$r" | python3 -I -c 'import sys,json; assert isinstance(json.load(sys.stdin), list)'

r="$(get "activity-reports/counts?activityType=JOB_PUBLISHED&from=$from&to=$to")"
echo "GET activity-reports/counts -> $(code_of "$r") $(json_of "$r")"; [ "$(code_of "$r")" = 200 ]

r="$(get "activity-reports/top-searches?from=$from&to=$to&limit=5")"
echo "GET activity-reports/top-searches -> $(code_of "$r")"; [ "$(code_of "$r")" = 200 ]

r="$(curl -sS -w '\n%{http_code}' -H "X-Stub-User: 00000000-0000-4000-8000-0000000000aa;roles=JOB_SEEKER" "$B/activity-retention-rules")"
echo "GET activity-retention-rules as JOB_SEEKER -> $(code_of "$r")"; [ "$(code_of "$r")" = 403 ]

rec="$(psql_q "select count(*) from activity_tracking.activity_record")"
echo "activity_tracking.activity_record rows: $rec"; [ "$rec" -gt 0 ]
