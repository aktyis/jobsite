#!/usr/bin/env bash
# Smoke BC-08 partner-integration -> BC-07: a PARTNER registers (stub PARTNER header), reads the
# standard job schema, saves and activates a data mapping, and uploads a CSV after approval; the
# import worker completes the run and #35 makes BC-07 create a PARTNER posting. Approval and the MoL
# flag are BC-14 commands with no REST endpoint (PartnerAdministrationApi), so the script sets them
# in the partner_integration schema, as BC-14 would through the API. Fresh partner per run.
set -euo pipefail
ROOT="$(cd "$(dirname "$0")/../.." && pwd)"
B="${BASE_URL:-http://localhost:8080}/api/v1"
n=$(( (RANDOM * 32768 + RANDOM) % 9000000 + 1000000 ))
user="$(python3 -I -c 'import uuid; print(uuid.uuid4())')"
H="X-Stub-User: $user;roles=PARTNER;mfa=false"

code_of() { echo "${1##*$'\n'}"; }
json_of() { echo "${1%$'\n'*}"; }
field() { python3 -I -c 'import sys,json; v=json.load(sys.stdin).get(sys.argv[1]); print("" if v is None else v)' "$1"; }
psql_q() { (cd "$ROOT" && docker compose exec -T postgres psql -U jobsite -d jobsite -Atc "$1"); }

r="$(curl -sS -w '\n%{http_code}' -H "$H" "$B/partners/standard-job-schema")"
echo "GET /partners/standard-job-schema -> $(code_of "$r")"; [ "$(code_of "$r")" = 200 ]
json_of "$r" | python3 -I -c 'import sys,json; d=json.load(sys.stdin); assert d["fields"], d; print("standard fields:", len(d["fields"]))'

r="$(curl -sS -w '\n%{http_code}' -H "$H" -H 'Content-Type: application/json' -d \
  "{\"organizationName\":\"Smoke Partner $n\",\"website\":\"https://smoke-$n.example.ps\",\"contactName\":\"Smoke Contact\",\"contactEmail\":\"smoke-partner-$n@example.ps\",\"contactPhone\":\"+970599$n\"}" \
  "$B/partners")"
echo "POST /partners -> $(code_of "$r") $(json_of "$r")"; [ "$(code_of "$r")" = 201 ]
pid="$(json_of "$r" | field partnerId)"; [ -n "$pid" ]

psql_q "update partner_integration.partner_job_site set mol_recommended = true, status = 'APPROVED', approved_at = now() where id = '$pid'" >/dev/null

mappings='{"mappings":[{"partnerField":"job_id","standardField":"IDENTIFIER"},{"partnerField":"title","standardField":"TITLE"},{"partnerField":"details","standardField":"DESCRIPTION"},{"partnerField":"posted","standardField":"DATE_POSTED","transform":{"type":"DATE_FORMAT","pattern":"dd/MM/yyyy"}},{"partnerField":"deadline","standardField":"VALID_THROUGH","transform":{"type":"DATE_FORMAT","pattern":"dd/MM/yyyy"}},{"partnerField":"type","standardField":"EMPLOYMENT_TYPE","transform":{"type":"ENUM_LOOKUP","table":{"Full time":"FULL_TIME"}}},{"partnerField":"city","standardField":"JOB_LOCATION_GOVERNORATE"},{"partnerField":"link","standardField":"URL"}]}'
r="$(curl -sS -w '\n%{http_code}' -X PUT -H "$H" -H 'Content-Type: application/json' -d "$mappings" "$B/partners/$pid/data-mappings/draft")"
echo "PUT data-mappings/draft -> $(code_of "$r")"; [ "$(code_of "$r")" = 200 ]
r="$(curl -sS -w '\n%{http_code}' -X POST -H "$H" "$B/partners/$pid/data-mappings/1/activate")"
echo "POST data-mappings/1/activate -> $(code_of "$r")"; [ "$(code_of "$r")" = 200 ]

posted="$(python3 -I -c 'import datetime as d; print(d.date.today().strftime("%d/%m/%Y"))')"
until="$(python3 -I -c 'import datetime as d; print((d.date.today()+d.timedelta(days=30)).strftime("%d/%m/%Y"))')"
ref="SMOKE-$n"
csv="$(mktemp)"; trap 'rm -f "$csv"' EXIT
printf 'job_id,title,details,posted,deadline,type,city,link\r\n%s,Smoke Accountant,Keeps the books.,%s,%s,Full time,PS-HBN,https://jobs.example.ps/j/%s\r\n' "$ref" "$posted" "$until" "$ref" >"$csv"
r="$(curl -sS -w '\n%{http_code}' -H "$H" -F "file=@$csv;type=text/csv;filename=jobs.csv" "$B/partners/$pid/imports")"
echo "POST /partners/{id}/imports -> $(code_of "$r") $(json_of "$r")"; [ "$(code_of "$r")" = 202 ]
run="$(json_of "$r" | field importRunId)"; [ -n "$run" ]

status=""
for _ in $(seq 1 40); do
  r="$(curl -sS -w '\n%{http_code}' -H "$H" "$B/partners/$pid/imports/$run")"
  status="$(json_of "$r" | field status)"
  [ "$status" = COMPLETED ] || [ "$status" = FAILED ] && break; sleep 1
done
echo "import run status: $status $(json_of "$r")"; [ "$status" = COMPLETED ]
[ "$(json_of "$r" | field accepted)" = 1 ]

got=""
for _ in $(seq 1 30); do
  got="$(psql_q "select status || '/' || source_type from job_posting.job_posting where partner_id = '$pid' and external_job_ref = '$ref'")"
  [ -n "$got" ] && break; sleep 1
done
echo "BC-07 posting for $ref: $got"; [ "$got" = "ACTIVE/PARTNER" ]
