#!/usr/bin/env bash
# Smoke BC-01 identity-access: provision a staff account (stub ADMIN header, docker profile),
# set its password with the SMS reset code (LoggingMessageSender writes it to the app log),
# log in (201, first-login MFA enrollment), enroll TOTP, confirm -> 201 with tokens.
# A fresh account per run keeps the script repeatable on a persistent database.
set -euo pipefail
ROOT="$(cd "$(dirname "$0")/../.." && pwd)"
B="${BASE_URL:-http://localhost:8080}/api/v1"
ADMIN="00000000-0000-4000-8000-000000000001;roles=ADMIN;mfa=true"
PASS="Smoke-Pass1"
n=$(( (RANDOM * 32768 + RANDOM) % 900000 + 100000 ))
EMAIL="smoke-$n@jobsite.local"; MOB="+970599$n"

post() { # path json [extra curl args] -> body\ncode
  local p="$1" d="$2"; shift 2
  curl -sS -w '\n%{http_code}' -H 'Content-Type: application/json' "$@" -d "$d" "$B$p"
}
code_of() { echo "${1##*$'\n'}"; }
json_of() { echo "${1%$'\n'*}"; }
field() { python3 -I -c 'import sys,json; v=json.load(sys.stdin).get(sys.argv[1]); print("" if v is None else v)' "$1"; }

r="$(post /admin/staff-accounts "{\"email\":\"$EMAIL\",\"mobile\":\"$MOB\",\"roles\":[\"CONTENT_EDITOR\"],\"preferredLanguage\":\"EN\"}" -H "X-Stub-User: $ADMIN")"
echo "POST /admin/staff-accounts -> $(code_of "$r")"; [ "$(code_of "$r")" = 201 ]

code=""
for _ in $(seq 1 10); do
  code="$(cd "$ROOT" && docker compose logs app --since 2m 2>&1 | grep "password reset code for \*\*\*${MOB: -3} " | tail -1 | awk '{print $NF}')"
  [ -n "$code" ] && break; sleep 1
done
[ -n "$code" ] || { echo "no reset code in app log"; exit 1; }
r="$(post /password-resets "{\"loginName\":\"$EMAIL\",\"code\":\"$code\",\"newPassword\":\"$PASS\"}")"
echo "POST /password-resets -> $(code_of "$r")"; [ "$(code_of "$r")" = 204 ]

r="$(post /sessions "{\"loginName\":\"$EMAIL\",\"password\":\"$PASS\"}")"
echo "POST /sessions -> $(code_of "$r")"; [ "$(code_of "$r")" = 201 ]
tok="$(json_of "$r" | field mfaEnrollmentToken)"; [ -n "$tok" ]

r="$(post /sessions/mfa-enrollments "{\"mfaEnrollmentToken\":\"$tok\"}")"
echo "POST /sessions/mfa-enrollments -> $(code_of "$r")"; [ "$(code_of "$r")" = 201 ]
secret="$(json_of "$r" | field secretForManualEntry)"; [ -n "$secret" ]
otp="$(python3 -I -c 'import sys,base64,hmac,hashlib,struct,time
s=sys.argv[1].upper().replace(" ","");s+="="*(-len(s)%8);k=base64.b32decode(s)
h=hmac.new(k,struct.pack(">Q",int(time.time())//30),hashlib.sha1).digest();o=h[-1]&15
print("%06d"%((struct.unpack(">I",h[o:o+4])[0]&0x7fffffff)%1000000))' "$secret")"

r="$(post /sessions/mfa-enrollments/confirmations "{\"mfaEnrollmentToken\":\"$tok\",\"code\":\"$otp\"}")"
echo "POST /sessions/mfa-enrollments/confirmations -> $(code_of "$r")"; [ "$(code_of "$r")" = 201 ]
at="$(json_of "$r" | field accessToken)"; idt="$(json_of "$r" | field idToken)"
[ -n "$at" ] && [ -n "$idt" ] || { echo "login response has no tokens"; exit 1; }
echo "login: accessToken + idToken issued"
