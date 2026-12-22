#!/usr/bin/env bash
# Smoke BC-05 employer (+ BC-01): a guest registers an employer (BC-05 provisions the OWNER account
# in IAM), the owner activates it with the SMS code (LoggingMessageSender writes it to the app log),
# BC-05 turns ACTIVE through the outbox relay + inbox (#45 UserAccountActivated); the owner reads
# GET /employers/me (stub EMPLOYER_OWNER header, docker profile) and a guest reads the public
# company profile. A fresh employer per run keeps the script repeatable on a persistent database.
set -euo pipefail
ROOT="$(cd "$(dirname "$0")/../.." && pwd)"
B="${BASE_URL:-http://localhost:8080}/api/v1"
n=$(( (RANDOM * 32768 + RANDOM) % 9000000 + 1000000 ))
CID="SMOKE-$n"; EMAIL="smoke-employer-$n@jobsite.local"; MOB="+97056$n"; PASS="Smoke-Pass1"

code_of() { echo "${1##*$'\n'}"; }
json_of() { echo "${1%$'\n'*}"; }
field() { python3 -I -c 'import sys,json; v=json.load(sys.stdin).get(sys.argv[1]); print("" if v is None else v)' "$1"; }
psql_q() { (cd "$ROOT" && docker compose exec -T postgres psql -U jobsite -d jobsite -Atc "$1"); }

r="$(curl -sS -w '\n%{http_code}' -H 'Content-Type: application/json' -d \
  "{\"companyName\":\"Smoke Co $n\",\"email\":\"$EMAIL\",\"mobile\":\"$MOB\",\"companyId\":\"$CID\",\"registrationNumber\":\"R$CID\",\"vatNumber\":\"V$CID\",\"password\":\"$PASS\",\"preferredLanguage\":\"en\"}" \
  "$B/employers")"
echo "POST /employers -> $(code_of "$r") $(json_of "$r")"; [ "$(code_of "$r")" = 201 ]
eid="$(json_of "$r" | field employerId)"; [ -n "$eid" ]
owner="$(psql_q "select user_account_id from employer.employer_membership where employer_id = '$eid' and role = 'OWNER'")"
[ -n "$owner" ] || { echo "no OWNER membership for $eid"; exit 1; }

otp=""
for _ in $(seq 1 10); do
  otp="$(cd "$ROOT" && docker compose logs app --since 2m 2>&1 | grep "activation code for \*\*\*${MOB: -3} " | tail -1 | awk '{print $NF}')"
  [ -n "$otp" ] && break; sleep 1
done
[ -n "$otp" ] || { echo "no activation code in app log"; exit 1; }
r="$(curl -sS -w '\n%{http_code}' -H 'Content-Type: application/json' -d "{\"mobile\":\"$MOB\",\"code\":\"$otp\"}" "$B/account-activations")"
echo "POST /account-activations -> $(code_of "$r")"; [ "$(code_of "$r")" = 204 ]

H="X-Stub-User: $owner;roles=EMPLOYER_OWNER"
status=""
for _ in $(seq 1 20); do
  r="$(curl -sS -w '\n%{http_code}' -H "$H" "$B/employers/me")"
  [ "$(code_of "$r")" = 200 ] && status="$(json_of "$r" | field status)"
  [ "$status" = ACTIVE ] && break; sleep 1
done
echo "GET /employers/me -> $(code_of "$r"), status $status"
[ "$status" = ACTIVE ]
[ "$(json_of "$r" | field employerId)" = "$eid" ]

r="$(curl -sS -w '\n%{http_code}' "$B/employers/$eid/profile")"
echo "GET /employers/{id}/profile (guest) -> $(code_of "$r")"; [ "$(code_of "$r")" = 200 ]
json_of "$r" | python3 -I -c 'import sys,json; d=json.load(sys.stdin); assert d["employerId"]==sys.argv[1], d; print("public profile:", d.get("name"))' "$eid"
