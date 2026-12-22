#!/usr/bin/env bash
# Smoke BC-09 cv-job-analysis (no REST of its own): a seeker registers and activates (as in
# 40-job-seeker-profile.sh), uploads a CV PDF with section headings; BC-04 publishes #3, BC-09
# parses it (PARSED parsed_resume with SKILL fields, #10 in its outbox) and BC-04 turns #10 into
# pending suggestions (GET /job-seekers/me/parse-suggestions). Fresh seeker per run.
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
lines = ["Skills", "Java, Spring Boot, PostgreSQL", "Experience", "Software developer at the web team for the studio",
         "Education", "BSc Computer Science at the University of Birzeit", "This is the CV of a developer that is looking for a job"]
s = "BT /F1 12 Tf 72 740 Td 18 TL\n" + "".join("(%s) Tj T*\n" % l for l in lines) + "ET"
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
echo "POST /job-seekers/me/resume -> $(code_of "$r")"; [ "$(code_of "$r")" = 201 ]

st=""
for _ in $(seq 1 40); do
  st="$(psql_q "select status from cv_job_analysis.parsed_resume where job_seeker_id = '$id'")"
  [ "$st" = PARSED ] || [ "$st" = FAILED ] && break; sleep 1
done
echo "cv_job_analysis.parsed_resume status: $st"; [ "$st" = PARSED ]
skills="$(psql_q "select count(*) from cv_job_analysis.extracted_field f join cv_job_analysis.parsed_resume p on p.id = f.parsed_resume_id where p.job_seeker_id = '$id' and f.section = 'SKILL'")"
echo "extracted SKILL fields: $skills"; [ "$skills" -ge 3 ]
out="$(psql_q "select count(*) from cv_job_analysis.outbox where event_type = 'ResumeParsed' and aggregate_id = '$id'")"
echo "#10 ResumeParsed in the BC-09 outbox: $out"; [ "$out" = 1 ]

n_sug=0
for _ in $(seq 1 30); do
  r="$(curl -sS -w '\n%{http_code}' -H "$H" "$B/job-seekers/me/parse-suggestions")"
  n_sug="$(json_of "$r" | python3 -I -c 'import sys,json; print(len(json.load(sys.stdin).get("fields") or []))')"
  [ "$n_sug" -ge 3 ] && break; sleep 1
done
echo "GET /job-seekers/me/parse-suggestions -> $(code_of "$r"), $n_sug pending suggestions"
[ "$(code_of "$r")" = 200 ] && [ "$n_sug" -ge 3 ]
