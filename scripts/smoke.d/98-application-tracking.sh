#!/usr/bin/env bash
# Smoke BC-13 application-tracking (+ BC-04, BC-05, BC-07, BC-02, BC-10): a fresh employer publishes a
# posting and a fresh seeker completes onboarding level 2; the seeker applies at POST
# /job-seekers/me/applications (201 SUBMITTED, a second apply is 409), #40 JobApplied is in the
# application_tracking outbox and PROCESSED by BC-10, the seeker reads the application, the owner
# lists and opens it (VIEWED, no name or contact, #41 in the outbox), and a seeker / another caller
# is refused on the employer endpoints. Fresh employer, seeker and codes per run keep the script
# repeatable on a persistent database.
set -euo pipefail
ROOT="$(cd "$(dirname "$0")/../.." && pwd)"
B="${BASE_URL:-http://localhost:8080}/api/v1"
n=$(( (RANDOM * 32768 + RANDOM) % 9000000 + 1000000 ))
CID="SMOKEAP-$n"; EMAIL="smoke-ap-$n@jobsite.local"; MOB="+97059$n"; PASS="Smoke-Pass1"
n2=$(( n + 1 )); SEMAIL="smoke-aseeker-$n@jobsite.local"; SMOB="+97059$n2"
T="SA$n"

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
r="$(post "{\"companyName\":\"Smoke AP $n\",\"email\":\"$EMAIL\",\"mobile\":\"$MOB\",\"companyId\":\"$CID\",\"registrationNumber\":\"R$CID\",\"vatNumber\":\"V$CID\",\"password\":\"$PASS\",\"preferredLanguage\":\"en\"}" "$B/employers")"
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
body="{\"title\":\"Smoke Application Developer $n\",\"titleLanguage\":\"EN\",\"summary\":\"Smoke test posting.\",\"summaryLanguage\":\"EN\",\"occupationCode\":\"OCC-$T\",\"requiredSkills\":[{\"skillCode\":\"SK-$T\",\"importance\":\"REQUIRED\"}],\"contractType\":\"FULL_TIME\",\"educationLevel\":\"EDU-$T\",\"workArrangement\":\"ONLINE\",\"headcount\":1,\"languageRequirements\":[{\"language\":\"EN\",\"levelCode\":\"INTERMEDIATE\"}],\"salaryMin\":3000,\"salaryMax\":4000,\"salaryCurrency\":\"ILS\",\"deadline\":\"$deadline\",\"autoClose\":true,\"visibility\":\"PUBLIC\"}"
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

# apply
r="$(post "{\"jobPostingId\":\"$pid\"}" -H "$S" "$B/job-seekers/me/applications")"
echo "POST /job-seekers/me/applications -> $(code_of "$r")"; [ "$(code_of "$r")" = 201 ]
[ "$(json_of "$r" | field outcome)" = SUBMITTED ]
aid="$(json_of "$r" | field applicationId)"; [ -n "$aid" ]
r="$(post "{\"jobPostingId\":\"$pid\"}" -H "$S" "$B/job-seekers/me/applications")"
echo "POST /job-seekers/me/applications (again) -> $(code_of "$r")"; [ "$(code_of "$r")" = 409 ]
r="$(post "{\"jobPostingId\":\"$pid\"}" "$B/job-seekers/me/applications")"
echo "POST /job-seekers/me/applications anonymous -> $(code_of "$r")"; [ "$(code_of "$r")" = 401 ]

# #40 JobApplied in the BC-13 outbox, PROCESSED by BC-10
ev="$(psql_q "select event_id from application_tracking.outbox where event_type = 'JobApplied' and aggregate_id = '$aid'")"
[ -n "$ev" ] || { echo "no #40 in application_tracking.outbox"; exit 1; }
st=""
for _ in $(seq 1 30); do
  st="$(psql_q "select string_agg(distinct status, ',') from activity_tracking.inbox where event_id = '$ev'")"
  [ "$st" = PROCESSED ] && break; sleep 1
done
echo "BC-10 inbox of #40: $st"; [ "$st" = PROCESSED ]
bad="$(psql_q "select count(*) from application_tracking.inbox where status in ('REJECTED','FAILED','DEAD')")"
echo "application_tracking.inbox REJECTED/FAILED/DEAD rows: $bad"; [ "$bad" = 0 ]

# seeker REST
r="$(curl -sS -w '\n%{http_code}' -H "$S" "$B/job-seekers/me/applications/$aid")"
echo "GET /job-seekers/me/applications/{id} -> $(code_of "$r")"; [ "$(code_of "$r")" = 200 ]
[ "$(json_of "$r" | field status)" = SUBMITTED ]

# employer REST: list, open, authz
r="$(curl -sS -w '\n%{http_code}' -H "$H" "$B/employer-applications?jobPostingId=$pid")"
echo "GET /employer-applications (owner) -> $(code_of "$r")"; [ "$(code_of "$r")" = 200 ]
json_of "$r" | python3 -I -c 'import sys,json; d=json.load(sys.stdin); a=sys.argv[1]; assert [i["applicationId"] for i in d["items"]]==[a], d; print("application listed")' "$aid"
r="$(curl -sS -w '\n%{http_code}' -X POST -H "$S" "$B/employer-applications/$aid/open")"
echo "POST employer-applications/{id}/open as JOB_SEEKER -> $(code_of "$r")"; [ "$(code_of "$r")" = 403 ]
r="$(curl -sS -w '\n%{http_code}' -X POST "$B/employer-applications/$aid/open")"
echo "POST employer-applications/{id}/open anonymous -> $(code_of "$r")"; [ "$(code_of "$r")" = 401 ]
r="$(curl -sS -w '\n%{http_code}' -X POST -H "$H" "$B/employer-applications/$aid/open")"
echo "POST employer-applications/{id}/open (owner) -> $(code_of "$r")"; [ "$(code_of "$r")" = 200 ]
[ "$(json_of "$r" | field status)" = VIEWED ]
leak="$(json_of "$r" | grep -oE '.{0,20}("Applicant"|smoke-aseeker|\+97059).{0,20}' || true)"
[ -z "$leak" ] || { echo "employer view leaks seeker identity: $leak"; exit 1; }
out="$(psql_q "select count(*) from application_tracking.outbox where event_type = 'ApplicationStatusChanged' and aggregate_id = '$aid'")"
echo "#41 ApplicationStatusChanged in the application_tracking outbox: $out"; [ "$out" = 1 ]
