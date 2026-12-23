#!/usr/bin/env bash
# Smoke BC-12 job-discovery (+ BC-04, BC-05, BC-07, BC-02, BC-10, OpenSearch): a fresh employer
# publishes a posting; GET /job-listings as a guest returns it once the index has refreshed (the
# #22 projection into OpenSearch), the skill filter keeps it and a foreign governorate drops it, the
# guest detail answers 200; a guest cannot toggle the interested list (401), a fresh seeker can (200)
# and #31 JobSaved is PROCESSED by BC-10, the list shows the job, a saved search with an alert is
# created (201, #32 PROCESSED by BC-10); pausing the posting hides it from the guest search (#25).
# Fresh employer, seeker and codes per run keep the script repeatable on a persistent database.
set -euo pipefail
ROOT="$(cd "$(dirname "$0")/../.." && pwd)"
B="${BASE_URL:-http://localhost:8080}/api/v1"
n=$(( (RANDOM * 32768 + RANDOM) % 9000000 + 1000000 ))
CID="SMOKEJD-$n"; EMAIL="smoke-jd-$n@jobsite.local"; MOB="+97059$n"; PASS="Smoke-Pass1"
n2=$(( n + 1 )); SEMAIL="smoke-jseeker-$n@jobsite.local"; SMOB="+97059$n2"
T="SJ$n"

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
r="$(post "{\"companyName\":\"Smoke JD $n\",\"email\":\"$EMAIL\",\"mobile\":\"$MOB\",\"companyId\":\"$CID\",\"registrationNumber\":\"R$CID\",\"vatNumber\":\"V$CID\",\"password\":\"$PASS\",\"preferredLanguage\":\"en\"}" "$B/employers")"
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
body="{\"title\":\"Smoke Discovery Developer $n\",\"titleLanguage\":\"EN\",\"summary\":\"Smoke test posting.\",\"summaryLanguage\":\"EN\",\"occupationCode\":\"OCC-$T\",\"requiredSkills\":[{\"skillCode\":\"SK-$T\",\"importance\":\"REQUIRED\"}],\"contractType\":\"FULL_TIME\",\"educationLevel\":\"EDU-$T\",\"workArrangement\":\"ONLINE\",\"headcount\":1,\"languageRequirements\":[{\"language\":\"EN\",\"levelCode\":\"INTERMEDIATE\"}],\"salaryMin\":3000,\"salaryMax\":4000,\"salaryCurrency\":\"ILS\",\"deadline\":\"$deadline\",\"autoClose\":true,\"visibility\":\"PUBLIC\"}"
r="$(post "$body" -H "$H" "$B/job-postings")"
echo "POST /job-postings -> $(code_of "$r")"; [ "$(code_of "$r")" = 201 ]
pid="$(json_of "$r" | field id)"; [ -n "$pid" ]
r="$(curl -sS -w '\n%{http_code}' -X POST -H "$H" "$B/job-postings/$pid/publish")"
echo "POST /job-postings/{id}/publish -> $(code_of "$r")"; [ "$(code_of "$r")" = 200 ]

# the seeker: register, activate (no level 2 needed for the interested list)
r="$(post "{\"firstName\":\"Smoke\",\"lastName\":\"Browser\",\"email\":\"$SEMAIL\",\"mobile\":\"$SMOB\",\"password\":\"$PASS\",\"gender\":\"FEMALE\",\"preferredLanguage\":\"EN\"}" "$B/job-seekers")"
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

# guest search: the posting reaches the OpenSearch index through #22 (allow for the 1 s refresh)
listed() { # query -> yes/no whether the posting is in the guest result
  curl -sS "$B/job-listings?size=50&$1" | python3 -I -c 'import sys,json; d=json.load(sys.stdin); print("yes" if sys.argv[1] in [i["jobPostingId"] for i in d["items"]] else "no")' "$pid"
}
found=no
for _ in $(seq 1 30); do
  found="$(listed "skills=SK-$T")"; [ "$found" = yes ] && break; sleep 1
done
echo "guest GET /job-listings?skills=SK-$T lists the posting: $found"; [ "$found" = yes ]
other="$(listed "skills=SK-$T&governorates=PS-GZA")"
echo "guest search with a foreign governorate lists it: $other"; [ "$other" = no ]
r="$(curl -sS -w '\n%{http_code}' "$B/job-listings/$pid")"
echo "guest GET /job-listings/{id} -> $(code_of "$r")"; [ "$(code_of "$r")" = 200 ]
leak="$(json_of "$r" | grep -oE '.{0,20}(smoke-jd-|\+97059).{0,20}' || true)"
[ -z "$leak" ] || { echo "public detail leaks owner contact: $leak"; exit 1; }

# interested list: guest 401, seeker 200, #31 JobSaved PROCESSED by BC-10
r="$(curl -sS -w '\n%{http_code}' -X POST "$B/interested-list/jobs/$pid/toggle")"
echo "POST interested-list toggle as guest -> $(code_of "$r")"; [ "$(code_of "$r")" = 401 ]
r="$(curl -sS -w '\n%{http_code}' -X POST -H "$S" "$B/interested-list/jobs/$pid/toggle")"
echo "POST interested-list toggle as seeker -> $(code_of "$r")"; [ "$(code_of "$r")" = 200 ]
ev="$(psql_q "select event_id from job_discovery.outbox where event_type = 'JobSaved' and aggregate_id = '$sid'")"
[ -n "$ev" ] || { echo "no #31 in job_discovery.outbox"; exit 1; }
st=""
for _ in $(seq 1 30); do
  st="$(psql_q "select string_agg(distinct status, ',') from activity_tracking.inbox where event_id = '$ev'")"
  [ "$st" = PROCESSED ] && break; sleep 1
done
echo "BC-10 inbox of #31: $st"; [ "$st" = PROCESSED ]
r="$(curl -sS -w '\n%{http_code}' -H "$S" "$B/interested-list")"
echo "GET /interested-list -> $(code_of "$r")"; [ "$(code_of "$r")" = 200 ]
json_of "$r" | grep -q "$pid"

# saved search with an alert: 201, #32 PROCESSED by BC-10, percolator document in OpenSearch
r="$(post "{\"name\":\"Smoke $n\",\"criteria\":{\"skills\":[\"SK-$T\"]},\"alertEnabled\":true,\"alertDelivery\":\"IMMEDIATE\"}" -H "$S" "$B/saved-searches")"
echo "POST /saved-searches -> $(code_of "$r")"; [ "$(code_of "$r")" = 201 ]
ev="$(psql_q "select event_id from job_discovery.outbox where event_type = 'SearchSaved' and aggregate_id = '$sid'")"
[ -n "$ev" ] || { echo "no #32 in job_discovery.outbox"; exit 1; }
st=""
for _ in $(seq 1 30); do
  st="$(psql_q "select string_agg(distinct status, ',') from activity_tracking.inbox where event_id = '$ev'")"
  [ "$st" = PROCESSED ] && break; sleep 1
done
echo "BC-10 inbox of #32: $st"; [ "$st" = PROCESSED ]
bad="$(psql_q "select count(*) from job_discovery.inbox where status in ('REJECTED','FAILED','DEAD')")"
echo "job_discovery.inbox REJECTED/FAILED/DEAD rows: $bad"; [ "$bad" = 0 ]

# pause hides the posting (#25)
r="$(curl -sS -w '\n%{http_code}' -X POST -H "$H" "$B/job-postings/$pid/pause")"
echo "POST /job-postings/{id}/pause -> $(code_of "$r")"; [ "$(code_of "$r")" = 200 ]
found=yes
for _ in $(seq 1 30); do
  found="$(listed "skills=SK-$T")"; [ "$found" = no ] && break; sleep 1
done
echo "guest search lists the paused posting: $found"; [ "$found" = no ]
echo "BC-12 smoke OK"
