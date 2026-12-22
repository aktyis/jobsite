#!/usr/bin/env bash
# Smoke BC-04 job-seeker-profile (+ BC-01, BC-03): a guest registers as a job seeker (BC-04
# provisions the IAM account), activates it with the SMS code (LoggingMessageSender writes it to
# the app log), BC-04 turns ACTIVE through the outbox relay + inbox (#45 UserAccountActivated),
# then the seeker uploads a PDF CV (stub JOB_SEEKER header, docker profile): 201, DLS stores it as
# a JOB_SEEKER CV document and GET /job-seekers/me shows it as the current resume.
# A fresh seeker per run keeps the script repeatable on a persistent database.
set -euo pipefail
ROOT="$(cd "$(dirname "$0")/../.." && pwd)"
B="${BASE_URL:-http://localhost:8080}/api/v1"
n=$(( (RANDOM * 32768 + RANDOM) % 9000000 + 1000000 ))
EMAIL="smoke-seeker-$n@jobsite.local"; MOB="+97059$n"; PASS="Smoke-Pass1"

code_of() { echo "${1##*$'\n'}"; }
json_of() { echo "${1%$'\n'*}"; }
field() { python3 -I -c 'import sys,json; v=json.load(sys.stdin).get(sys.argv[1]); print("" if v is None else v)' "$1"; }
psql_q() { (cd "$ROOT" && docker compose exec -T postgres psql -U jobsite -d jobsite -Atc "$1"); }

r="$(curl -sS -w '\n%{http_code}' -H 'Content-Type: application/json' -d \
  "{\"firstName\":\"Smoke\",\"lastName\":\"Seeker\",\"email\":\"$EMAIL\",\"mobile\":\"$MOB\",\"password\":\"$PASS\",\"gender\":\"FEMALE\",\"preferredLanguage\":\"EN\"}" \
  "$B/job-seekers")"
echo "POST /job-seekers -> $(code_of "$r") $(json_of "$r")"; [ "$(code_of "$r")" = 201 ]
id="$(json_of "$r" | field jobSeekerId)"; [ -n "$id" ]

otp=""
for _ in $(seq 1 10); do
  otp="$(cd "$ROOT" && docker compose logs app --since 2m 2>&1 | grep "activation code for \*\*\*${MOB: -3} " | tail -1 | awk '{print $NF}')"
  [ -n "$otp" ] && break; sleep 1
done
[ -n "$otp" ] || { echo "no activation code in app log"; exit 1; }
r="$(curl -sS -w '\n%{http_code}' -H 'Content-Type: application/json' -d "{\"mobile\":\"$MOB\",\"code\":\"$otp\"}" "$B/account-activations")"
echo "POST /account-activations -> $(code_of "$r")"; [ "$(code_of "$r")" = 204 ]

H="X-Stub-User: $id;roles=JOB_SEEKER"
status=""
for _ in $(seq 1 20); do
  r="$(curl -sS -w '\n%{http_code}' -H "$H" "$B/job-seekers/me")"
  [ "$(code_of "$r")" = 200 ] && status="$(json_of "$r" | field accountStatus)"
  [ "$status" = ACTIVE ] && break; sleep 1
done
echo "GET /job-seekers/me -> $(code_of "$r"), accountStatus $status"
[ "$status" = ACTIVE ]

pdf="$(mktemp -t smoke-cv).pdf"; trap 'rm -f "$pdf"' EXIT
python3 -I - "$pdf" <<'PY'
import sys
s = "BT /F1 18 Tf 72 720 Td (Smoke CV) Tj ET"
objs = ["<< /Type /Catalog /Pages 2 0 R >>", "<< /Type /Pages /Kids [3 0 R] /Count 1 >>",
        "<< /Type /Page /Parent 2 0 R /MediaBox [0 0 612 792] /Contents 4 0 R /Resources << /Font << /F1 5 0 R >> >> >>",
        "<< /Length %d >>\nstream\n%s\nendstream" % (len(s), s),
        "<< /Type /Font /Subtype /Type1 /BaseFont /Helvetica >>"]
out, offs = "%PDF-1.4\n", []
for i, o in enumerate(objs):
    offs.append(len(out)); out += "%d 0 obj\n%s\nendobj\n" % (i + 1, o)
x = len(out)
out += "xref\n0 %d\n0000000000 65535 f \n" % (len(objs) + 1) + "".join("%010d 00000 n \n" % o for o in offs)
out += "trailer\n<< /Size %d /Root 1 0 R >>\nstartxref\n%d\n%%%%EOF\n" % (len(objs) + 1, x)
open(sys.argv[1], "wb").write(out.encode("ascii"))
PY
r="$(curl -sS -w '\n%{http_code}' -H "$H" -F "file=@$pdf;type=application/pdf;filename=cv.pdf" "$B/job-seekers/me/resume")"
echo "POST /job-seekers/me/resume -> $(code_of "$r") $(json_of "$r")"; [ "$(code_of "$r")" = 201 ]

docs="$(psql_q "select count(*) from document_language.document where owner_id = '$id' and owner_type = 'JOB_SEEKER' and purpose = 'CV' and deleted_at is null")"
echo "document_language.document JOB_SEEKER CV rows: $docs"; [ "$docs" = 1 ]
r="$(curl -sS -w '\n%{http_code}' -H "$H" "$B/job-seekers/me")"
echo "GET /job-seekers/me -> $(code_of "$r")"; [ "$(code_of "$r")" = 200 ]
json_of "$r" | python3 -I -c 'import sys,json; c=json.load(sys.stdin).get("currentResume"); assert c, "no currentResume"; print("currentResume:", c)'
