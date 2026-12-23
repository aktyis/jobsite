#!/usr/bin/env bash
# Smoke BC-14 back-office (+ BC-05, BC-01): a fresh employer registers and activates; its real #21b
# (automatic check UNAVAILABLE) puts it into the BC-14 verification queue (back_office schema); the
# staff-only API refuses an anonymous caller (401) and a JOB_SEEKER (403); an officer opens the case
# and approves it (200 ACCEPTED, BC-05 VERIFIED, one audit entry readable by the admin, #38 published
# with reason null, the real #21a empties the queue entry); an admin changes a system setting and
# restores it (#39 and #38 in the back_office outbox); PUT on the audit log is 405. Fresh employer
# per run keeps the script repeatable on a persistent database.
set -euo pipefail
ROOT="$(cd "$(dirname "$0")/../.." && pwd)"
B="${BASE_URL:-http://localhost:8080}/api/v1"
n=$(( (RANDOM * 32768 + RANDOM) % 9000000 + 1000000 ))
CID="SMOKEBO-$n"; EMAIL="smoke-bo-$n@jobsite.local"; MOB="+97059$n"; PASS="Smoke-Pass1"

code_of() { echo "${1##*$'\n'}"; }
json_of() { echo "${1%$'\n'*}"; }
field() { python3 -I -c 'import sys,json; v=json.load(sys.stdin).get(sys.argv[1]); print("" if v is None else v)' "$1"; }
psql_q() { (cd "$ROOT" && docker compose exec -T postgres psql -U jobsite -d jobsite -Atc "$1"); }
post() { curl -sS -w '\n%{http_code}' -H 'Content-Type: application/json' "${@:2}" -d "$1"; }
put() { curl -sS -w '\n%{http_code}' -X PUT -H 'Content-Type: application/json' "${@:2}" -d "$1"; }
wait_for() { # description, sql, expected
  local v=""
  for _ in $(seq 1 60); do
    v="$(psql_q "$2")"; [ "$v" = "$3" ] && return 0; sleep 1
  done
  echo "timeout: $1 (last '$v', expected '$3')"; exit 1
}

# employer + owner, activated by OTP (the auto-check worker then fails with REGISTRY_UNAVAILABLE)
r="$(post "{\"companyName\":\"Smoke BO $n\",\"email\":\"$EMAIL\",\"mobile\":\"$MOB\",\"companyId\":\"$CID\",\"registrationNumber\":\"R$CID\",\"vatNumber\":\"V$CID\",\"password\":\"$PASS\",\"preferredLanguage\":\"en\"}" "$B/employers")"
echo "POST /employers -> $(code_of "$r")"; [ "$(code_of "$r")" = 201 ]
eid="$(json_of "$r" | field employerId)"; [ -n "$eid" ]
otp=""
for _ in $(seq 1 10); do
  otp="$(cd "$ROOT" && docker compose logs app --since 2m 2>&1 | grep "activation code for \*\*\*${MOB: -3} " | tail -1 | awk '{print $NF}')"
  [ -n "$otp" ] && break; sleep 1
done
[ -n "$otp" ] || { echo "no activation code in app log"; exit 1; }
r="$(post "{\"mobile\":\"$MOB\",\"code\":\"$otp\"}" "$B/account-activations")"
echo "POST /account-activations -> $(code_of "$r")"; [ "$(code_of "$r")" = 204 ]

# #21b -> BC-14 queue
wait_for "queue entry of $eid" "select state from back_office.verification_queue_entry where employer_id = '$eid'" PENDING
echo "verification queue entry: PENDING"

admin_id="$(psql_q "select user_account_id from identity_access.user_account where email = 'admin@jobsite.local'")"
[ -n "$admin_id" ] || { echo "no bootstrap admin"; exit 1; }
A="X-Stub-User: $admin_id;roles=ADMIN;mfa=true"
O="X-Stub-User: $(python3 -I -c 'import uuid; print(uuid.uuid4())');roles=VERIFICATION_OFFICER;mfa=true"
S="X-Stub-User: $(python3 -I -c 'import uuid; print(uuid.uuid4())');roles=JOB_SEEKER"

# staff-only
r="$(curl -sS -w '\n%{http_code}' "$B/admin/verification-queue/$eid")"
echo "GET /admin/verification-queue/{id} anonymous -> $(code_of "$r")"; [ "$(code_of "$r")" = 401 ]
r="$(curl -sS -w '\n%{http_code}' -H "$S" "$B/admin/verification-queue/$eid")"
echo "GET /admin/verification-queue/{id} as JOB_SEEKER -> $(code_of "$r")"; [ "$(code_of "$r")" = 403 ]
r="$(curl -sS -w '\n%{http_code}' -H "$O" "$B/admin/system-settings")"
echo "GET /admin/system-settings as officer -> $(code_of "$r")"; [ "$(code_of "$r")" = 403 ]

# officer opens and approves
r="$(curl -sS -w '\n%{http_code}' -H "$O" "$B/admin/verification-queue/$eid")"
echo "GET /admin/verification-queue/{id} (officer) -> $(code_of "$r")"; [ "$(code_of "$r")" = 200 ]
r="$(curl -sS -w '\n%{http_code}' -X POST -H "$O" "$B/admin/verification-queue/$eid/approval")"
echo "POST /admin/verification-queue/{id}/approval -> $(code_of "$r")"; [ "$(code_of "$r")" = 200 ]
[ "$(json_of "$r" | field outcome)" = ACCEPTED ]
aid="$(json_of "$r" | field auditEntryId)"; [ -n "$aid" ]
[ "$(psql_q "select verification_status from employer.employer where id = '$eid'")" = VERIFIED ]
echo "BC-05 verification_status: VERIFIED"
r="$(curl -sS -w '\n%{http_code}' -H "$A" "$B/admin/audit-entries?targetId=$eid&action=APPROVE_EMPLOYER_VERIFICATION")"
echo "GET /admin/audit-entries -> $(code_of "$r")"; [ "$(code_of "$r")" = 200 ]
json_of "$r" | python3 -I -c 'import sys,json; d=json.load(sys.stdin); a=sys.argv[1]; assert [i["id"] for i in d["items"]]==[a] and d["items"][0]["outcome"]=="ACCEPTED", d; print("audit entry listed")' "$aid"
wait_for "#38 of the approval" "select count(*) from back_office.outbox where event_type = 'ModerationActionRecorded' and aggregate_id = '$aid' and payload::jsonb->>'reason' is null and status = 'PUBLISHED'" 1
echo "#38 published with reason null"
wait_for "queue entry removed by #21a" "select count(*) from back_office.verification_queue_entry where employer_id = '$eid'" 0
echo "queue entry removed"

# system setting: change, #39 + #38, restore
key="identity-access.access-log-retention-days"
cur="$(psql_q "select value from back_office.system_setting where setting_key = '$key'")"; [ -n "$cur" ]
new=$(( cur + 1 ))
r="$(put "{\"value\":\"$new\",\"reason\":\"smoke\"}" -H "$A" "$B/admin/system-settings/$key")"
echo "PUT /admin/system-settings/$key -> $(code_of "$r")"; [ "$(code_of "$r")" = 200 ]
sid="$(json_of "$r" | field auditEntryId)"; [ -n "$sid" ]
wait_for "#39 and #38 of the setting change" "select count(*) from back_office.outbox where status = 'PUBLISHED' and ((event_type = 'ModerationActionRecorded' and aggregate_id = '$sid') or (event_type = 'SystemSettingChanged' and payload::jsonb->>'settingKey' = '$key' and payload::jsonb->>'newValue' = '$new'))" 2
r="$(put "{\"value\":\"$cur\",\"reason\":\"smoke restore\"}" -H "$A" "$B/admin/system-settings/$key")"
echo "PUT /admin/system-settings/$key (restore) -> $(code_of "$r")"; [ "$(code_of "$r")" = 200 ]

# the audit log is insert-only
r="$(put '{}' -H "$A" "$B/admin/audit-entries/$aid")"
echo "PUT /admin/audit-entries/{id} -> $(code_of "$r")"; [ "$(code_of "$r")" = 405 ]

bad="$(psql_q "select count(*) from back_office.inbox where status in ('REJECTED','FAILED','DEAD')")"
echo "back_office.inbox REJECTED/FAILED/DEAD rows: $bad"; [ "$bad" = 0 ]
