#!/usr/bin/env bash
# Smoke BC-15 notification (+ BC-13, BC-07, BC-05, BC-04, BC-01): a fresh employer publishes a posting
# and a fresh seeker applies (the e-mail addresses are marked verified in IAM, as the verification
# token is only sent to the logging message sender); the real #40 JobApplied reaches BC-15: in-app
# items for the seeker and the employer owner (REST, owner only, anonymous 401), e-mail deliveries
# reach DELIVERED through the guarded stub gateway, the admin delivery log lists them with a masked
# address and no raw address, preferences and mark-all-read work, notification.inbox has no
# REJECTED/FAILED/DEAD row, and neither address appears in the application log. Fresh employer,
# seeker and codes per run keep the script repeatable on a persistent database.
set -euo pipefail
ROOT="$(cd "$(dirname "$0")/../.." && pwd)"
B="${BASE_URL:-http://localhost:8080}/api/v1"
n=$(( (RANDOM * 32768 + RANDOM) % 9000000 + 1000000 ))
CID="SMOKENT-$n"; EMAIL="smoke-nt-$n@jobsite.local"; MOB="+97059$n"; PASS="Smoke-Pass1"
n2=$(( n + 1 )); SEMAIL="smoke-nseeker-$n@jobsite.local"; SMOB="+97059$n2"
T="SN$n"

code_of() { echo "${1##*$'\n'}"; }
json_of() { echo "${1%$'\n'*}"; }
field() { python3 -I -c 'import sys,json; v=json.load(sys.stdin).get(sys.argv[1]); print("" if v is None else v)' "$1"; }
psql_q() { (cd "$ROOT" && docker compose exec -T postgres psql -U jobsite -d jobsite -Atc "$1"); }
post() { curl -sS -w '\n%{http_code}' -H 'Content-Type: application/json' "${@:2}" -d "$1"; }
put() { curl -sS -w '\n%{http_code}' -X PUT -H 'Content-Type: application/json' "${@:2}" -d "$1"; }
activate() { # mobile
  local otp=""
  for _ in $(seq 1 10); do
    otp="$(cd "$ROOT" && docker compose logs app --since 2m 2>&1 | grep "activation code for \*\*\*${1: -3} " | tail -1 | awk '{print $NF}')"
    [ -n "$otp" ] && break; sleep 1
  done
  [ -n "$otp" ] || { echo "no activation code in app log"; exit 1; }
  r="$(post "{\"mobile\":\"$1\",\"code\":\"$otp\"}" "$B/account-activations")"
  echo "POST /account-activations -> $(code_of "$r")"; [ "$(code_of "$r")" = 204 ]
}

# employer + owner
r="$(post "{\"companyName\":\"Smoke NT $n\",\"email\":\"$EMAIL\",\"mobile\":\"$MOB\",\"companyId\":\"$CID\",\"registrationNumber\":\"R$CID\",\"vatNumber\":\"V$CID\",\"password\":\"$PASS\",\"preferredLanguage\":\"en\"}" "$B/employers")"
echo "POST /employers -> $(code_of "$r")"; [ "$(code_of "$r")" = 201 ]
eid="$(json_of "$r" | field employerId)"
owner="$(psql_q "select user_account_id from employer.employer_membership where employer_id = '$eid' and role = 'OWNER'")"
[ -n "$owner" ]
activate "$MOB"

# taxonomy: occupation, skill, education level in one release (bootstrap ADMIN)
admin_id="$(psql_q "select user_account_id from identity_access.user_account where email = 'admin@jobsite.local'")"
[ -n "$admin_id" ] || { echo "no bootstrap admin"; exit 1; }
A="X-Stub-User: $admin_id;roles=ADMIN;mfa=true"
CS="$B/taxonomy-change-sets/current"
rank=$(( $(date +%s) % 1000000 + 1000 ))
for spec in \
  "occupations|{\"code\":\"OCC-$T\",\"labelAr\":\"مهنة $T\",\"labelEn\":\"Occupation $T\"}" \
  "skills|{\"code\":\"SK-$T\",\"labelAr\":\"مهارة $T\",\"labelEn\":\"Skill $T\",\"skillType\":\"HARD\",\"synonyms\":[]}" \
  "reference-lists/EDUCATION_LEVEL/items|{\"code\":\"EDU-$T\",\"labelAr\":\"تعليم $T\",\"labelEn\":\"Education $T\",\"order\":$rank,\"attributes\":{}}"; do
  r="$(post "${spec#*|}" -H "$A" "$CS/${spec%%|*}")"
  echo "POST $CS/${spec%%|*} -> $(code_of "$r")"; [ "$(code_of "$r")" = 201 ]
done
r="$(curl -sS -w '\n%{http_code}' -X POST -H "$A" "$B/taxonomy-releases")"
echo "POST /taxonomy-releases -> $(code_of "$r")"; [ "$(code_of "$r")" = 201 ]

# the posting
H="X-Stub-User: $owner;roles=EMPLOYER_OWNER"
deadline="$(python3 -I -c 'import datetime as d; print(d.date.today()+d.timedelta(days=30))')"
body="{\"title\":\"Smoke Notification Developer $n\",\"titleLanguage\":\"EN\",\"summary\":\"Smoke test posting.\",\"summaryLanguage\":\"EN\",\"occupationCode\":\"OCC-$T\",\"requiredSkills\":[{\"skillCode\":\"SK-$T\",\"importance\":\"REQUIRED\"}],\"contractType\":\"FULL_TIME\",\"educationLevel\":\"EDU-$T\",\"workArrangement\":\"ONLINE\",\"headcount\":1,\"languageRequirements\":[{\"language\":\"EN\",\"levelCode\":\"INTERMEDIATE\"}],\"salaryMin\":3000,\"salaryMax\":4000,\"salaryCurrency\":\"ILS\",\"deadline\":\"$deadline\",\"autoClose\":true,\"visibility\":\"PUBLIC\"}"
r="$(post "$body" -H "$H" "$B/job-postings")"
echo "POST /job-postings -> $(code_of "$r")"; [ "$(code_of "$r")" = 201 ]
pid="$(json_of "$r" | field id)"; [ -n "$pid" ]
r="$(curl -sS -w '\n%{http_code}' -X POST -H "$H" "$B/job-postings/$pid/publish")"
echo "POST /job-postings/{id}/publish -> $(code_of "$r")"; [ "$(code_of "$r")" = 200 ]

# the seeker: register, activate, level 2 (education, skills, address)
r="$(post "{\"firstName\":\"Smoke\",\"lastName\":\"Applicant\",\"email\":\"$SEMAIL\",\"mobile\":\"$SMOB\",\"password\":\"$PASS\",\"gender\":\"FEMALE\",\"preferredLanguage\":\"EN\"}" "$B/job-seekers")"
echo "POST /job-seekers -> $(code_of "$r")"; [ "$(code_of "$r")" = 201 ]
sid="$(json_of "$r" | field jobSeekerId)"; [ -n "$sid" ]
activate "$SMOB"
S="X-Stub-User: $sid;roles=JOB_SEEKER"
status=""
for _ in $(seq 1 20); do
  r="$(curl -sS -w '\n%{http_code}' -H "$S" "$B/job-seekers/me")"
  [ "$(code_of "$r")" = 200 ] && status="$(json_of "$r" | field accountStatus)"
  [ "$status" = ACTIVE ] && break; sleep 1
done
[ "$status" = ACTIVE ]
for spec in \
  "EDUCATION|{\"entries\":[{\"educationLevel\":\"EDU-$T\",\"fieldOfStudy\":\"Computer Science\",\"institution\":\"Birzeit University\",\"startDate\":\"2015-09-01\",\"endDate\":\"2019-06-30\"}]}" \
  "SKILLS|{\"entries\":[{\"skillCode\":\"SK-$T\",\"importance\":\"PRIMARY\",\"skillType\":\"HARD\"}]}" \
  "ADDRESSES|{\"current\":{\"governorate\":\"PS-RBH\",\"locality\":null,\"line\":\"Main street 1\"}}"; do
  r="$(put "${spec#*|}" -H "$S" "$B/job-seekers/me/sections/${spec%%|*}")"
  echo "PUT /job-seekers/me/sections/${spec%%|*} -> $(code_of "$r")"; [ "$(code_of "$r")" = 200 ]
done
r="$(post '{}' -H "$S" "$B/job-seekers/me/onboarding-levels/2/completion")"
echo "POST onboarding-levels/2/completion -> $(code_of "$r") $(json_of "$r")"; [ "$(code_of "$r")" = 200 ]
[ "$(json_of "$r" | field eligibleForMatching)" = True ] || [ "$(json_of "$r" | field eligibleForMatching)" = true ]

wait_for() { # description, sql, expected
  local v=""
  for _ in $(seq 1 60); do
    v="$(psql_q "$2")"; [ "$v" = "$3" ] && return 0; sleep 1
  done
  echo "timeout: $1 (last '$v', expected '$3')"; exit 1
}
# the IAM verification token goes to the logging sender: set the flag POST /email-verifications sets
psql_q "update identity_access.user_account set email_verified = true where user_account_id in ('$sid', '$owner')" >/dev/null
# BC-15 mails the seeker's registration welcome too, so only assert on the application types

# apply -> #40
r="$(post "{\"jobPostingId\":\"$pid\"}" -H "$S" "$B/job-seekers/me/applications")"
echo "POST /job-seekers/me/applications -> $(code_of "$r")"; [ "$(code_of "$r")" = 201 ]
aid="$(json_of "$r" | field applicationId)"; [ -n "$aid" ]
ev="$(psql_q "select event_id from application_tracking.outbox where event_type = 'JobApplied' and aggregate_id = '$aid'")"
[ -n "$ev" ] || { echo "no #40 in application_tracking.outbox"; exit 1; }
wait_for "BC-15 inbox of #40" "select string_agg(distinct status, ',') from notification.inbox where event_id = '$ev'" PROCESSED
echo "BC-15 inbox of #40: PROCESSED"

# in-app items and DELIVERED e-mails
wait_for "seeker in-app item" "select count(*) from notification.in_app_notification where recipient_id = '$sid' and notification_type = 'APPLICATION_CONFIRMATION'" 1
wait_for "owner in-app item" "select count(*) from notification.in_app_notification where recipient_id = '$owner' and notification_type = 'NEW_APPLICATION'" 1
wait_for "seeker e-mail" "select status from notification.delivery where recipient_id = '$sid' and notification_type = 'APPLICATION_CONFIRMATION' and channel = 'EMAIL'" DELIVERED
wait_for "owner e-mail" "select status from notification.delivery where recipient_id = '$owner' and notification_type = 'NEW_APPLICATION' and channel = 'EMAIL'" DELIVERED
echo "in-app items created, e-mails DELIVERED through the stub gateway"

# REST: the owner of the item only
r="$(curl -sS -w '\n%{http_code}' -H "$S" "$B/notifications")"
echo "GET /notifications (seeker) -> $(code_of "$r")"; [ "$(code_of "$r")" = 200 ]
json_of "$r" | python3 -I -c 'import sys,json; d=json.load(sys.stdin); t=[i["type"] for i in d["items"]]; assert "APPLICATION_CONFIRMATION" in t and "NEW_APPLICATION" not in t, t; print("seeker list:", sorted(set(t)))'
nid="$(json_of "$r" | python3 -I -c 'import sys,json; d=json.load(sys.stdin); print([i["id"] for i in d["items"] if i["type"]=="APPLICATION_CONFIRMATION"][0])')"
r="$(curl -sS -w '\n%{http_code}' -H "$H" "$B/notifications")"
echo "GET /notifications (employer owner) -> $(code_of "$r")"; [ "$(code_of "$r")" = 200 ]
json_of "$r" | python3 -I -c 'import sys,json; d=json.load(sys.stdin); t=[i["type"] for i in d["items"]]; assert "NEW_APPLICATION" in t, t; print("owner list:", sorted(set(t)))'
r="$(curl -sS -w '\n%{http_code}' "$B/notifications")"
echo "GET /notifications anonymous -> $(code_of "$r")"; [ "$(code_of "$r")" = 401 ]
r="$(curl -sS -w '\n%{http_code}' -X POST -H "$H" "$B/notifications/$nid/read")"
echo "POST /notifications/{id}/read by another user -> $(code_of "$r")"; [ "$(code_of "$r")" = 404 ] || [ "$(code_of "$r")" = 403 ]
r="$(curl -sS -w '\n%{http_code}' -X POST -H "$S" "$B/notifications/$nid/read")"
echo "POST /notifications/{id}/read by the owner -> $(code_of "$r")"; [ "$(code_of "$r")" = 204 ]
r="$(curl -sS -w '\n%{http_code}' -X POST -H "$S" "$B/notifications/read-all")"
echo "POST /notifications/read-all -> $(code_of "$r")"; [ "$(code_of "$r")" = 200 ]
r="$(curl -sS -w '\n%{http_code}' -H "$S" "$B/notifications/unread-count")"
echo "GET /notifications/unread-count -> $(code_of "$r")"; [ "$(code_of "$r")" = 200 ]; [ "$(json_of "$r" | field count)" = 0 ]

# preferences
r="$(curl -sS -w '\n%{http_code}' -H "$S" "$B/notification-preferences/me")"
echo "GET /notification-preferences/me -> $(code_of "$r")"; [ "$(code_of "$r")" = 200 ]
r="$(put '{"types":[{"type":"SEEKER_REACTIVATED","emailEnabled":false,"inAppEnabled":true,"emailFrequency":"IMMEDIATE"}]}' -H "$S" "$B/notification-preferences/me")"
echo "PUT /notification-preferences/me -> $(code_of "$r")"; [ "$(code_of "$r")" = 200 ]

# admin delivery log: staff only, masked address, no raw address
r="$(curl -sS -w '\n%{http_code}' -H "$S" "$B/admin/notification-deliveries?recipientId=$sid")"
echo "GET /admin/notification-deliveries as JOB_SEEKER -> $(code_of "$r")"; [ "$(code_of "$r")" = 403 ]
r="$(curl -sS -w '\n%{http_code}' -H "$A" "$B/admin/notification-deliveries?recipientId=$sid&type=APPLICATION_CONFIRMATION")"
echo "GET /admin/notification-deliveries as ADMIN -> $(code_of "$r")"; [ "$(code_of "$r")" = 200 ]
json_of "$r" | python3 -I -c 'import sys,json; raw=sys.stdin.read(); assert sys.argv[1] not in raw and sys.argv[2] not in raw, "raw address in the log"; d=json.loads(raw); assert d["items"], d; print("delivery log: masked", d["items"][0].get("maskedAddress"))' "$SEMAIL" "$SMOB"

# privacy and health: no REJECTED/FAILED/DEAD inbox rows, no address in the application log
bad="$(psql_q "select count(*) from notification.inbox where status in ('REJECTED','FAILED','DEAD')")"
echo "notification.inbox REJECTED/FAILED/DEAD rows: $bad"; [ "$bad" = 0 ]
leaks="$(cd "$ROOT" && docker compose logs app 2>&1 | grep -c -F -e "$SEMAIL" -e "$EMAIL" -e "$SMOB" || true)"
echo "application log lines with a smoke address or mobile: $leaks"; [ "$leaks" = 0 ]
