#!/usr/bin/env bash
# Smoke BC-07 job-posting (+ BC-05, BC-02, BC-01): a fresh employer is registered and activated (as
# in 50-employer.sh); the bootstrap ADMIN adds an occupation, a skill and an education level in a
# BC-02 release; the OWNER creates a posting over REST with those codes and publishes it (ACTIVE);
# its #22 JobPublished leaves the job_posting outbox through the relay (PUBLISHED). A fresh employer
# and fresh codes per run keep the script repeatable on a persistent database.
set -euo pipefail
ROOT="$(cd "$(dirname "$0")/../.." && pwd)"
B="${BASE_URL:-http://localhost:8080}/api/v1"
n=$(( (RANDOM * 32768 + RANDOM) % 9000000 + 1000000 ))
CID="SMOKEJP-$n"; EMAIL="smoke-jp-$n@jobsite.local"; MOB="+97059$n"; PASS="Smoke-Pass1"
T="SJ$n"

code_of() { echo "${1##*$'\n'}"; }
json_of() { echo "${1%$'\n'*}"; }
field() { python3 -I -c 'import sys,json; v=json.load(sys.stdin).get(sys.argv[1]); print("" if v is None else v)' "$1"; }
psql_q() { (cd "$ROOT" && docker compose exec -T postgres psql -U jobsite -d jobsite -Atc "$1"); }
post() { curl -sS -w '\n%{http_code}' -H 'Content-Type: application/json' "${@:2}" -d "$1"; }

# employer + owner
r="$(post "{\"companyName\":\"Smoke JP $n\",\"email\":\"$EMAIL\",\"mobile\":\"$MOB\",\"companyId\":\"$CID\",\"registrationNumber\":\"R$CID\",\"vatNumber\":\"V$CID\",\"password\":\"$PASS\",\"preferredLanguage\":\"en\"}" "$B/employers")"
echo "POST /employers -> $(code_of "$r")"; [ "$(code_of "$r")" = 201 ]
eid="$(json_of "$r" | field employerId)"
owner="$(psql_q "select user_account_id from employer.employer_membership where employer_id = '$eid' and role = 'OWNER'")"
[ -n "$owner" ]
otp=""
for _ in $(seq 1 10); do
  otp="$(cd "$ROOT" && docker compose logs app --since 2m 2>&1 | grep "activation code for \*\*\*${MOB: -3} " | tail -1 | awk '{print $NF}')"
  [ -n "$otp" ] && break; sleep 1
done
[ -n "$otp" ] || { echo "no activation code in app log"; exit 1; }
r="$(post "{\"mobile\":\"$MOB\",\"code\":\"$otp\"}" "$B/account-activations")"
echo "POST /account-activations -> $(code_of "$r")"; [ "$(code_of "$r")" = 204 ]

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
body="{\"title\":\"Smoke Developer $n\",\"titleLanguage\":\"EN\",\"summary\":\"Smoke test posting.\",\"summaryLanguage\":\"EN\",\"occupationCode\":\"OCC-$T\",\"requiredSkills\":[{\"skillCode\":\"SK-$T\",\"importance\":\"REQUIRED\"}],\"contractType\":\"FULL_TIME\",\"educationLevel\":\"EDU-$T\",\"workArrangement\":\"ONLINE\",\"headcount\":1,\"languageRequirements\":[{\"language\":\"EN\",\"levelCode\":\"INTERMEDIATE\"}],\"salaryMin\":3000,\"salaryMax\":4000,\"salaryCurrency\":\"ILS\",\"deadline\":\"$deadline\",\"autoClose\":true,\"visibility\":\"PUBLIC\"}"
r="$(post "$body" -H "$H" "$B/job-postings")"
echo "POST /job-postings -> $(code_of "$r") $(json_of "$r")"; [ "$(code_of "$r")" = 201 ]
pid="$(json_of "$r" | field id)"; [ -n "$pid" ]
r="$(curl -sS -w '\n%{http_code}' -X POST -H "$H" "$B/job-postings/$pid/publish")"
echo "POST /job-postings/{id}/publish -> $(code_of "$r")"; [ "$(code_of "$r")" = 200 ]
[ "$(json_of "$r" | field status)" = ACTIVE ]
r="$(curl -sS -w '\n%{http_code}' -H "$H" "$B/job-postings/$pid")"
echo "GET /job-postings/{id} -> $(code_of "$r")"; [ "$(code_of "$r")" = 200 ]
[ "$(json_of "$r" | field status)" = ACTIVE ]

# #22 JobPublished is relayed out of the job_posting outbox
st=""
for _ in $(seq 1 20); do
  st="$(psql_q "select status from job_posting.outbox where event_type = 'JobPublished' and aggregate_id = '$pid'")"
  [ "$st" = PUBLISHED ] && break; sleep 1
done
echo "job_posting.outbox JobPublished status: $st"; [ "$st" = PUBLISHED ]
