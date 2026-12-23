#!/usr/bin/env bash
# Smoke BC-11 matching (+ BC-04, BC-05, BC-07, BC-09, BC-02): a fresh employer publishes a posting
# (#22 -> BC-09 #13 -> BC-11 job view) and a fresh seeker completes onboarding level 2 (#12 -> BC-11
# seeker view); the BC-11 worker computes the match (matching.match ABOVE_THRESHOLD, #14 in the
# matching outbox), the seeker reads the job at GET /job-seekers/me/job-recommendations, the owner
# reads the ranked candidates, and a seeker / anonymous caller is refused on the employer endpoint.
# Fresh employer, seeker and codes per run keep the script repeatable on a persistent database.
set -euo pipefail
ROOT="$(cd "$(dirname "$0")/../.." && pwd)"
B="${BASE_URL:-http://localhost:8080}/api/v1"
n=$(( (RANDOM * 32768 + RANDOM) % 9000000 + 1000000 ))
CID="SMOKEMA-$n"; EMAIL="smoke-ma-$n@jobsite.local"; MOB="+97059$n"; PASS="Smoke-Pass1"
n2=$(( n + 1 )); SEMAIL="smoke-mseeker-$n@jobsite.local"; SMOB="+97059$n2"
T="SM$n"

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
r="$(post "{\"companyName\":\"Smoke MA $n\",\"email\":\"$EMAIL\",\"mobile\":\"$MOB\",\"companyId\":\"$CID\",\"registrationNumber\":\"R$CID\",\"vatNumber\":\"V$CID\",\"password\":\"$PASS\",\"preferredLanguage\":\"en\"}" "$B/employers")"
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
body="{\"title\":\"Smoke Matching Developer $n\",\"titleLanguage\":\"EN\",\"summary\":\"Smoke test posting.\",\"summaryLanguage\":\"EN\",\"occupationCode\":\"OCC-$T\",\"requiredSkills\":[{\"skillCode\":\"SK-$T\",\"importance\":\"REQUIRED\"}],\"contractType\":\"FULL_TIME\",\"educationLevel\":\"EDU-$T\",\"workArrangement\":\"ONLINE\",\"headcount\":1,\"languageRequirements\":[{\"language\":\"EN\",\"levelCode\":\"INTERMEDIATE\"}],\"salaryMin\":3000,\"salaryMax\":4000,\"salaryCurrency\":\"ILS\",\"deadline\":\"$deadline\",\"autoClose\":true,\"visibility\":\"PUBLIC\"}"
r="$(post "$body" -H "$H" "$B/job-postings")"
echo "POST /job-postings -> $(code_of "$r")"; [ "$(code_of "$r")" = 201 ]
pid="$(json_of "$r" | field id)"; [ -n "$pid" ]
r="$(curl -sS -w '\n%{http_code}' -X POST -H "$H" "$B/job-postings/$pid/publish")"
echo "POST /job-postings/{id}/publish -> $(code_of "$r")"; [ "$(code_of "$r")" = 200 ]

# the seeker: register, activate, level 2 (education, skills, address)
r="$(post "{\"firstName\":\"Smoke\",\"lastName\":\"Matcher\",\"email\":\"$SEMAIL\",\"mobile\":\"$SMOB\",\"password\":\"$PASS\",\"gender\":\"FEMALE\",\"preferredLanguage\":\"EN\"}" "$B/job-seekers")"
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

# BC-11: #22/#13/#12 projected, the worker computes the match, #14 published
st=""
for _ in $(seq 1 40); do
  st="$(psql_q "select state from matching.match where job_seeker_id = '$sid' and job_posting_id = '$pid'")"
  [ "$st" = ABOVE_THRESHOLD ] && break; sleep 1
done
echo "matching.match state: $st"; [ "$st" = ABOVE_THRESHOLD ]
out="$(psql_q "select count(*) from matching.outbox where event_type = 'MatchGenerated' and aggregate_id = '$sid:$pid'")"
echo "#14 MatchGenerated in the matching outbox: $out"; [ "$out" = 1 ]
bad="$(psql_q "select count(*) from matching.inbox where status in ('REJECTED','FAILED','DEAD')")"
echo "matching.inbox REJECTED/FAILED/DEAD rows: $bad"; [ "$bad" = 0 ]

# REST
r="$(curl -sS -w '\n%{http_code}' -H "$S" "$B/job-seekers/me/job-recommendations?size=50")"
echo "GET job-recommendations -> $(code_of "$r")"; [ "$(code_of "$r")" = 200 ]
json_of "$r" | python3 -I -c 'import sys,json; d=json.load(sys.stdin); p=sys.argv[1]; m=[i for i in d["items"] if i["jobPostingId"]==p]; assert m and m[0]["matchPercentage"]>=60, d; print("recommended, match", m[0]["matchPercentage"])' "$pid"
r="$(curl -sS -w '\n%{http_code}' -H "$H" "$B/job-postings/$pid/candidates")"
echo "GET candidates (owner) -> $(code_of "$r")"; [ "$(code_of "$r")" = 200 ]
json_of "$r" | python3 -I -c 'import sys,json; d=json.load(sys.stdin); s=sys.argv[1]; assert any(i["jobSeekerId"]==s for i in d["items"]), d; print("candidate listed")' "$sid"
r="$(curl -sS -w '\n%{http_code}' -H "$S" "$B/job-postings/$pid/candidates")"
echo "GET candidates as JOB_SEEKER -> $(code_of "$r")"; [ "$(code_of "$r")" = 403 ]
r="$(curl -sS -w '\n%{http_code}' "$B/job-postings/$pid/candidates")"
echo "GET candidates anonymous -> $(code_of "$r")"; [ "$(code_of "$r")" = 401 ]
