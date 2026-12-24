#!/usr/bin/env python3
"""Seed the LOCAL DEV JobSite backend with synthetic data through its REAL REST API.

No SQL. Standard library only. Sequential calls. Idempotent: it reads what exists (state file,
login by e-mail, taxonomy lookups, the employer's own posting list) and skips it.

Environment:
  BASE_URL       default http://localhost:8080
  AUTH           stub (default; X-Stub-User header) | bearer (Authorization: Bearer ...)
  ADMIN_ID       stub mode: user-account id put in the admin header (any UUID works in stub mode)
  ADMIN_TOKEN    bearer mode: an ADMIN access token (with MFA satisfied) for the admin calls
  APP_CONTAINER  docker container whose log carries the "[stub SMS] activation code ..." lines
  ACTIVATION_SOURCE  docker (default; scrape `docker logs`) | none (assume accounts are active)

Seeker / employer calls: in `stub` mode the account id is sent in X-Stub-User (id from POST
/sessions); in `bearer` mode every account logs in with POST /sessions and uses its own access token.
All accounts have the password Demo#12345 and an @example.com address.
"""
import base64
import datetime as dt
import json
import os
import re
import subprocess
import sys
import time
import urllib.error
import urllib.parse
import urllib.request
from pathlib import Path

BASE_URL = os.environ.get("BASE_URL", "http://localhost:8080").rstrip("/")
API = BASE_URL + "/api/v1"
AUTH = os.environ.get("AUTH", "stub").lower()
ADMIN_ID = os.environ.get("ADMIN_ID", "00000000-0000-4000-8000-00000000ad01")
ADMIN_TOKEN = os.environ.get("ADMIN_TOKEN", "")
CONTAINER = os.environ.get("APP_CONTAINER", "jobsite-local-app-1")
ACTIVATION_SOURCE = os.environ.get("ACTIVATION_SOURCE", "docker").lower()
PASSWORD = "Demo#12345"
STATE_FILE = Path(__file__).resolve().with_name(".seed-state.json")
TODAY = dt.date.today()

if AUTH not in ("stub", "bearer"):
    sys.exit("AUTH must be 'stub' or 'bearer'")
if AUTH == "bearer" and not ADMIN_TOKEN:
    sys.exit("AUTH=bearer needs ADMIN_TOKEN (an ADMIN access token) for the admin calls")

# ----------------------------------------------------------------------------- state / logging

STATE = {}
if STATE_FILE.exists():
    try:
        STATE = json.loads(STATE_FILE.read_text())
    except ValueError:
        STATE = {}
for _k in ("seekers", "employers", "postings", "applications", "flags", "saved_searches", "saved_jobs"):
    STATE.setdefault(_k, {})


def save_state():
    STATE_FILE.write_text(json.dumps(STATE, indent=2, sort_keys=True, ensure_ascii=False))


FAILURES = []  # (what, status, brief)
SERVER_ERRORS = []
CREATED = {}  # counters of things this run created


def say(msg):
    print(msg, flush=True)


def bump(name, n=1):
    CREATED[name] = CREATED.get(name, 0) + n


# ----------------------------------------------------------------------------- http


class Resp:
    def __init__(self, status, raw):
        self.status = status
        self.raw = raw
        try:
            self.data = json.loads(raw) if raw else None
        except ValueError:
            self.data = None

    @property
    def ok(self):
        return 200 <= self.status < 300

    def code(self):
        return (self.data or {}).get("code") if isinstance(self.data, dict) else None

    def brief(self):
        return (self.raw or "")[:300].replace("\n", " ")


def http(method, path, body=None, headers=None, params=None, timeout=60):
    url = API + path if path.startswith("/") else path
    if params:
        url += "?" + urllib.parse.urlencode(params, doseq=True)
    data = None
    hdrs = {"Accept": "application/json"}
    if body is not None:
        data = json.dumps(body).encode()
        hdrs["Content-Type"] = "application/json"
    elif method in ("POST", "PUT", "PATCH"):
        hdrs["Content-Type"] = "application/json"
        data = b""
    hdrs.update(headers or {})
    req = urllib.request.Request(url, data=data, method=method, headers=hdrs)
    try:
        with urllib.request.urlopen(req, timeout=timeout) as r:
            resp = Resp(r.status, r.read().decode("utf-8", "replace"))
    except urllib.error.HTTPError as e:
        resp = Resp(e.code, e.read().decode("utf-8", "replace"))
    except urllib.error.URLError as e:
        sys.exit("cannot reach %s: %s" % (url, e))
    if resp.status >= 500:
        SERVER_ERRORS.append((method + " " + path, resp.status, resp.brief()))
    return resp


def expect(what, resp, *ok_codes, allow=()):
    """True if the response status is wanted; otherwise record a failure (unless in allow)."""
    wanted = ok_codes or (200, 201, 202, 204)
    if resp.status in wanted:
        return True
    if resp.status in allow or resp.code() in allow:
        return False
    FAILURES.append((what, resp.status, resp.brief()))
    say("  !! %s -> %s %s" % (what, resp.status, resp.brief()))
    return False


# ----------------------------------------------------------------------------- identities

ACCOUNTS = {}  # email -> {"id":..., "token":..., "role":...}


def jwt_sub(token):
    payload = token.split(".")[1]
    payload += "=" * (-len(payload) % 4)
    return json.loads(base64.urlsafe_b64decode(payload))["sub"]


def login(email, role):
    """POST /sessions: returns (user account id, access token) or None."""
    if email in ACCOUNTS:
        return ACCOUNTS[email]
    r = http("POST", "/sessions", {"loginName": email, "password": PASSWORD})
    if r.status != 201 or not isinstance(r.data, dict) or not r.data.get("accessToken"):
        return None
    ACCOUNTS[email] = {"id": jwt_sub(r.data["accessToken"]), "token": r.data["accessToken"], "role": role}
    return ACCOUNTS[email]


ADMIN = {"admin": True}


def hdr(who):
    """Auth headers for ADMIN or for an (email, role) account."""
    if who is None:
        return {}
    if who is ADMIN:
        if AUTH == "bearer":
            return {"Authorization": "Bearer " + ADMIN_TOKEN}
        return {"X-Stub-User": "%s;roles=ADMIN;mfa=true" % ADMIN_ID}
    email, role, uid = who
    if AUTH == "bearer":
        acct = login(email, role)
        if not acct:
            sys.exit("cannot log in as " + email)
        return {"Authorization": "Bearer " + acct["token"]}
    return {"X-Stub-User": "%s;roles=%s" % (uid, role)}


def call(method, path, who=None, body=None, params=None, extra=None):
    h = hdr(who)
    h.update(extra or {})
    return http(method, path, body, h, params)


# ----------------------------------------------------------------------------- activation codes

OTP_RE = re.compile(r"activation code for \*\*\*(\d{3}) \((?:EN|AR)\): (\d+)")


def scrape_code(mobile, since):
    for _ in range(20):
        out = subprocess.run(
            ["docker", "logs", "--since", since, CONTAINER], capture_output=True, text=True
        )
        text = (out.stdout or "") + (out.stderr or "")
        hits = [m for m in OTP_RE.findall(text) if m[0] == mobile[-3:]]
        if hits:
            return hits[-1][1]
        time.sleep(1)
    return None


def now_marker():
    return (dt.datetime.now(dt.timezone.utc) - dt.timedelta(seconds=3)).strftime("%Y-%m-%dT%H:%M:%SZ")


def activate(mobile, since):
    if ACTIVATION_SOURCE != "docker":
        return True
    code = scrape_code(mobile, since)
    if not code:
        FAILURES.append(("activation code for " + mobile, 0, "not found in docker logs"))
        return False
    r = http("POST", "/account-activations", {"mobile": mobile, "code": code})
    return expect("activate " + mobile, r, 204)


# ----------------------------------------------------------------------------- taxonomy data

INDUSTRIES = [
    ("IND-ICT", "تكنولوجيا المعلومات", "Information Technology"),
    ("IND-HLT", "الصحة والرعاية", "Healthcare"),
    ("IND-CON", "البناء والإنشاءات", "Construction"),
    ("IND-FIN", "المالية والمصارف", "Finance and Banking"),
    ("IND-MFG", "التصنيع والصناعات الغذائية", "Manufacturing and Food"),
    ("IND-TRM", "السياحة والضيافة", "Tourism and Hospitality"),
    ("IND-AGR", "الزراعة", "Agriculture"),
    ("IND-EDU", "التعليم والتدريب", "Education and Training"),
    ("IND-RTL", "التجارة والتجزئة", "Retail and Trade"),
    ("IND-NGO", "المؤسسات الأهلية", "Non-profit and NGOs"),
]
EDU_LEVELS = [
    ("EDU-HS", "ثانوية عامة", "High school", 10),
    ("EDU-DIP", "دبلوم", "Diploma", 20),
    ("EDU-BSC", "بكالوريوس", "Bachelor's degree", 30),
    ("EDU-MSC", "ماجستير", "Master's degree", 40),
    ("EDU-PHD", "دكتوراه", "Doctorate", 50),
]
COMPANY_SIZES = [
    ("SIZE-S", "1-10 موظفين", "1-10 employees", 10),
    ("SIZE-M", "11-50 موظفا", "11-50 employees", 20),
    ("SIZE-L", "51-200 موظف", "51-200 employees", 30),
    ("SIZE-XL", "أكثر من 200 موظف", "201+ employees", 40),
]
OCCUPATIONS = [
    ("OCC-SWE", "مهندس برمجيات", "Software Engineer"),
    ("OCC-FEW", "مطور واجهات أمامية", "Front-end Developer"),
    ("OCC-DATA", "محلل بيانات", "Data Analyst"),
    ("OCC-QA", "مهندس ضمان الجودة", "QA Engineer"),
    ("OCC-DEVOPS", "مهندس عمليات التطوير", "DevOps Engineer"),
    ("OCC-NUR", "ممرض مسجل", "Registered Nurse"),
    ("OCC-PHA", "صيدلاني", "Pharmacist"),
    ("OCC-DOC", "طبيب عام", "General Practitioner"),
    ("OCC-LAB", "فني مختبر", "Lab Technician"),
    ("OCC-CIV", "مهندس مدني", "Civil Engineer"),
    ("OCC-ARC", "مهندس معماري", "Architect"),
    ("OCC-FOR", "مشرف موقع", "Site Foreman"),
    ("OCC-PM", "مدير مشاريع", "Project Manager"),
    ("OCC-ACC", "محاسب", "Accountant"),
    ("OCC-BNK", "موظف مصرف", "Bank Teller"),
    ("OCC-FIN", "محلل مالي", "Financial Analyst"),
    ("OCC-FOOD", "مشغل إنتاج غذائي", "Food Production Operator"),
    ("OCC-QC", "مفتش مراقبة جودة", "Quality Control Inspector"),
    ("OCC-HOT", "موظف استقبال فندق", "Hotel Receptionist"),
    ("OCC-GUIDE", "مرشد سياحي", "Tour Guide"),
    ("OCC-AGR", "مهندس زراعي", "Agronomist"),
    ("OCC-TCH", "معلم", "Teacher"),
    ("OCC-SALES", "مندوب مبيعات", "Sales Representative"),
    ("OCC-HR", "موظف موارد بشرية", "HR Officer"),
    ("OCC-DRV", "سائق توصيل", "Delivery Driver"),
]
SKILLS = [
    ("SK-JAVA", "جافا", "Java", "HARD"),
    ("SK-JS", "جافاسكربت", "JavaScript", "HARD"),
    ("SK-PY", "بايثون", "Python", "HARD"),
    ("SK-SQL", "قواعد بيانات SQL", "SQL", "HARD"),
    ("SK-REACT", "رياكت", "React", "HARD"),
    ("SK-DOCKER", "دوكر", "Docker", "HARD"),
    ("SK-EXCEL", "إكسل", "Excel", "HARD"),
    ("SK-BOOK", "مسك الدفاتر", "Bookkeeping", "HARD"),
    ("SK-PATIENT", "رعاية المرضى", "Patient care", "HARD"),
    ("SK-AUTOCAD", "أوتوكاد", "AutoCAD", "HARD"),
    ("SK-PLAN", "تخطيط المشاريع", "Project planning", "HARD"),
    ("SK-FOODSAFE", "سلامة الغذاء", "Food safety", "HARD"),
    ("SK-AGRI", "إدارة المحاصيل", "Crop management", "HARD"),
    ("SK-TEACH", "إدارة الصف", "Classroom management", "HARD"),
    ("SK-DRIVE", "رخصة قيادة", "Driving license", "HARD"),
    ("SK-SALES", "تقنيات البيع", "Sales techniques", "HARD"),
    ("SK-HRM", "إدارة الموارد البشرية", "HR management", "HARD"),
    ("SK-COMM", "التواصل", "Communication", "SOFT"),
    ("SK-TEAM", "العمل الجماعي", "Teamwork", "SOFT"),
    ("SK-LEAD", "القيادة", "Leadership", "SOFT"),
    ("SK-CS", "خدمة العملاء", "Customer service", "SOFT"),
    ("SK-PROBLEM", "حل المشكلات", "Problem solving", "SOFT"),
]
TRAININGS = [
    ("TRN-FSD", "معسكر تطوير الويب", "Full-stack web bootcamp", "Example Training Center"),
    ("TRN-NURS", "دورة الإسعافات الأولية", "First aid certificate", "Example Health Academy"),
    ("TRN-PMP", "إدارة المشاريع التطبيقية", "Applied project management", "Example Business School"),
]

GOVS = [
    "PS-JEN", "PS-TBS", "PS-TKM", "PS-NBS", "PS-QQA", "PS-SLT", "PS-RBH", "PS-JRH",
    "PS-JEM", "PS-BTH", "PS-HBN", "PS-NGZ", "PS-GZA", "PS-DEB", "PS-KYS", "PS-RFH",
]


def seed_taxonomy():
    say("== taxonomy (admin change set -> release)")
    cs = "/taxonomy-change-sets/current"
    proposed = 0

    def item_missing(path):
        return http("GET", path).status == 404

    def propose(what, path, body):
        nonlocal proposed
        r = call("POST", cs + path, ADMIN, body)
        if r.status == 201:
            proposed += 1
        else:
            expect("taxonomy " + what, r, 201, allow=(409, 422))

    for listkey, rows in (("INDUSTRY", INDUSTRIES), ("EDUCATION_LEVEL", EDU_LEVELS), ("COMPANY_SIZE", COMPANY_SIZES)):
        existing = {i["code"] for i in (http("GET", "/reference-lists/" + listkey).data or {}).get("items", [])}
        for row in rows:
            if row[0] in existing:
                continue
            order = row[3] if len(row) > 3 else 100 + INDUSTRIES.index(row)
            propose(row[0], "/reference-lists/%s/items" % listkey,
                    {"code": row[0], "labelAr": row[1], "labelEn": row[2], "order": order, "attributes": {}})
    for code, ar, en in OCCUPATIONS:
        if item_missing("/occupations/" + code):
            propose(code, "/occupations", {"code": code, "labelAr": ar, "labelEn": en})
    for code, ar, en, typ in SKILLS:
        if item_missing("/skills/" + code):
            propose(code, "/skills", {"code": code, "labelAr": ar, "labelEn": en, "skillType": typ, "synonyms": []})
    for code, ar, en, provider in TRAININGS:
        if item_missing("/training-programs/" + code):
            propose(code, "/training-programs", {"code": code, "labelAr": ar, "labelEn": en, "provider": provider})
    if proposed:
        r = call("POST", "/taxonomy-releases", ADMIN)
        if expect("publish taxonomy release", r, 201):
            say("  released taxonomy version %s with %d new items" % ((r.data or {}).get("version"), proposed))
            bump("taxonomy items", proposed)
    else:
        say("  taxonomy already complete")


# ----------------------------------------------------------------------------- seekers

SEEKERS = [
    # first, last, email-local, gender, language, home governorate, education, occupation, skills, years
    ("Omar", "Haddad", "omar.haddad", "MALE", "EN", "PS-RBH", "EDU-BSC", "OCC-SWE", ["SK-JAVA", "SK-SQL", "SK-TEAM"], 4),
    ("Layla", "Khoury", "layla.khoury", "FEMALE", "EN", "PS-JEM", "EDU-BSC", "OCC-NUR", ["SK-PATIENT", "SK-COMM"], 6),
    ("Yousef", "Barghouti", "yousef.barghouti", "MALE", "EN", "PS-RBH", "EDU-MSC", "OCC-DATA", ["SK-PY", "SK-SQL", "SK-EXCEL"], 5),
    ("Maya", "Nasser", "maya.nasser", "FEMALE", "EN", "PS-NBS", "EDU-BSC", "OCC-FEW", ["SK-JS", "SK-REACT", "SK-PROBLEM"], 3),
    ("Khaled", "Odeh", "khaled.odeh", "MALE", "EN", "PS-HBN", "EDU-DIP", "OCC-FOOD", ["SK-FOODSAFE", "SK-TEAM"], 7),
    ("Rana", "Salameh", "rana.salameh", "FEMALE", "EN", "PS-BTH", "EDU-BSC", "OCC-HOT", ["SK-CS", "SK-COMM"], 2),
    ("Tariq", "Mansour", "tariq.mansour", "MALE", "EN", "PS-GZA", "EDU-BSC", "OCC-CIV", ["SK-AUTOCAD", "SK-PLAN"], 8),
    ("Dina", "Shaheen", "dina.shaheen", "FEMALE", "EN", "PS-JEN", "EDU-BSC", "OCC-TCH", ["SK-TEACH", "SK-COMM"], 5),
    ("محمد", "الخطيب", "mohammad.khatib", "MALE", "AR", "PS-NBS", "EDU-BSC", "OCC-ACC", ["SK-BOOK", "SK-EXCEL"], 6),
    ("فاطمة", "النجار", "fatima.najjar", "FEMALE", "AR", "PS-GZA", "EDU-MSC", "OCC-PHA", ["SK-PATIENT", "SK-COMM"], 4),
    ("أحمد", "صالح", "ahmad.saleh", "MALE", "AR", "PS-HBN", "EDU-BSC", "OCC-QA", ["SK-JS", "SK-PY", "SK-PROBLEM"], 3),
    ("نور", "العلي", "nour.ali", "FEMALE", "AR", "PS-TKM", "EDU-BSC", "OCC-HR", ["SK-HRM", "SK-COMM", "SK-LEAD"], 5),
    ("سامر", "حمدان", "samer.hamdan", "MALE", "AR", "PS-SLT", "EDU-DIP", "OCC-AGR", ["SK-AGRI", "SK-DRIVE"], 9),
    ("Hala", "Qasem", "hala.qasem", "FEMALE", "EN", "PS-KYS", "EDU-BSC", "OCC-FIN", ["SK-EXCEL", "SK-PLAN"], 2),
    ("Ziad", "Taha", "ziad.taha", "MALE", "EN", "PS-QQA", "EDU-HS", "OCC-SALES", ["SK-SALES", "SK-CS", "SK-DRIVE"], 4),
]
SEEKER_BASE = 101


def seeker_defs():
    for i, s in enumerate(SEEKERS):
        yield {
            "first": s[0], "last": s[1], "email": s[2] + "@example.com", "gender": s[3], "lang": s[4],
            "gov": s[5], "edu": s[6], "occ": s[7], "skills": s[8], "years": s[9],
            "mobile": "+97059900%04d" % (SEEKER_BASE + i),
        }


def seeker_who(d):
    return (d["email"], "JOB_SEEKER", STATE["seekers"][d["email"]]["id"])


def seed_seekers():
    say("== job seekers")
    for d in seeker_defs():
        st = STATE["seekers"].get(d["email"])
        if st and st.get("active"):
            continue
        st = st or {}
        if "id" not in st:
            since = now_marker()
            r = http("POST", "/job-seekers", {
                "firstName": d["first"], "lastName": d["last"], "email": d["email"], "mobile": d["mobile"],
                "password": PASSWORD, "gender": d["gender"], "preferredLanguage": d["lang"]})
            if r.status == 201:
                st["id"] = r.data["jobSeekerId"]
                bump("job seekers")
                STATE["seekers"][d["email"]] = st
                save_state()
                if activate(d["mobile"], since):
                    st["active"] = True
            else:
                # already registered by an earlier run that lost its state: log in to get the id
                acct = login(d["email"], "JOB_SEEKER")
                if acct:
                    st["id"], st["active"] = acct["id"], True
                    say("  %s exists (found by login)" % d["email"])
                elif r.code() in ("JOB_SEEKER_PROFILE_EMAIL_TAKEN", "JOB_SEEKER_PROFILE_MOBILE_TAKEN") or r.status == 409:
                    say("  %s registered but not active; resending activation" % d["email"])
                    since = now_marker()
                    http("POST", "/account-activations/resends", {"mobile": d["mobile"]})
                    acct = None
                    if activate(d["mobile"], since):
                        acct = login(d["email"], "JOB_SEEKER")
                    if acct:
                        st["id"], st["active"] = acct["id"], True
                else:
                    expect("register seeker " + d["email"], r, 201)
                    continue
        elif not st.get("active"):
            since = now_marker()
            http("POST", "/account-activations/resends", {"mobile": d["mobile"]})
            if activate(d["mobile"], since):
                st["active"] = True
        STATE["seekers"][d["email"]] = st
        save_state()
        say("  seeker %s %s" % (d["email"], "ACTIVE" if st.get("active") else "NOT ACTIVE"))


def wait_active_seeker(d, tries=15):
    who = seeker_who(d)
    for _ in range(tries):
        r = call("GET", "/job-seekers/me", who)
        if r.status == 200 and (r.data or {}).get("accountStatus") == "ACTIVE":
            return True
        time.sleep(1)
    return False


def seed_seeker_profiles():
    say("== job seeker profiles")
    for d in seeker_defs():
        st = STATE["seekers"].get(d["email"], {})
        if not st.get("active") or st.get("profile"):
            continue
        if not wait_active_seeker(d):
            FAILURES.append(("seeker never became ACTIVE: " + d["email"], 0, ""))
            continue
        who = seeker_who(d)
        ok = True
        y = TODAY.year
        sections = [
            ("EDUCATION", {"entries": [{"educationLevel": d["edu"], "fieldOfStudy": "General studies",
                                         "institution": "Example University", "startDate": "%d-09-01" % (y - d["years"] - 4),
                                         "endDate": "%d-06-30" % (y - d["years"])}]}),
            ("SKILLS", {"entries": [{"skillCode": c, "importance": "PRIMARY" if i == 0 else "SECONDARY",
                                     "skillType": "SOFT" if c in ("SK-COMM", "SK-TEAM", "SK-LEAD", "SK-CS", "SK-PROBLEM") else "HARD"}
                                    for i, c in enumerate(d["skills"])]}),
            ("ADDRESSES", {"current": {"governorate": d["gov"], "locality": None, "line": "Example street 1"}}),
            ("EXPERIENCE", {"entries": [{"company": "Example Employer Ltd", "occupationCode": d["occ"],
                                         "roleTitle": dict((o[0], o[2]) for o in OCCUPATIONS)[d["occ"]],
                                         "from": "%d-%02d" % (y - d["years"], 1), "to": "%d-%02d" % (y - 1, 12)}]}),
            ("SOCIAL_AND_BIO", {"links": [{"label": "Portfolio", "url": "https://example.com/" + d["email"].split("@")[0]}],
                                "bio": "Synthetic demo profile with %d years of experience." % d["years"],
                                "personalStatement": "Looking for a new opportunity.", "language": "EN"}),
        ]
        if d["occ"] in ("OCC-SWE", "OCC-FEW"):
            sections.append(("TRAINING", {"entries": [{"trainingProgramCode": "TRN-FSD", "title": "Full-stack web bootcamp",
                                                       "issuer": "Example Training Center", "date": "%d-05-15" % (y - 2)}]}))
        if d["years"] >= 5:
            sections.append(("RECENT_SALARY", {"amount": 3000 + 150 * d["years"], "currency": "ILS"}))
        for name, body in sections:
            r = call("PUT", "/job-seekers/me/sections/" + name, who, body)
            ok &= expect("seeker %s section %s" % (d["email"], name), r, 200)
        r = call("PUT", "/job-seekers/me/preferences", who, {
            "jobTypes": ["FULL_TIME"], "industryCodes": [], "locations": [{"governorate": d["gov"], "locality": None}],
            "salaryRange": {"min": 2500, "max": 7000, "currency": "ILS"}, "workArrangements": ["PHYSICAL", "HYBRID"]})
        ok &= expect("seeker %s preferences" % d["email"], r, 200)
        r = call("POST", "/job-seekers/me/onboarding-levels/2/completion", who, {})
        ok &= expect("seeker %s level 2" % d["email"], r, 200)
        if ok:
            st["profile"] = True
            STATE["seekers"][d["email"]] = st
            save_state()
            bump("seeker profiles")
            say("  profile %s complete" % d["email"])


# ----------------------------------------------------------------------------- employers

EMPLOYERS = [
    # key, name, email, mobile index, industry, size, governorate, locality, language
    ("NSH", "Nablus Software Hub", "hr.nablus-software@example.com", 201, "IND-ICT", "SIZE-M", "PS-NBS", "Nablus city", "en"),
    ("AQM", "Al-Quds Medical Center", "hr.alquds-medical@example.com", 202, "IND-HLT", "SIZE-XL", "PS-JEM", "Beit Hanina", "ar"),
    ("GBC", "Gaza Build Co", "hr.gaza-build@example.com", 203, "IND-CON", "SIZE-L", "PS-GZA", "Gaza city", "en"),
    ("HFI", "Hebron Food Industries", "hr.hebron-food@example.com", 204, "IND-MFG", "SIZE-L", "PS-HBN", "Hebron", "en"),
    ("RFT", "Ramallah Fintech", "hr.ramallah-fintech@example.com", 205, "IND-FIN", "SIZE-M", "PS-RBH", "Al-Bireh", "en"),
    ("BTG", "Bethlehem Tourism Group", "hr.bethlehem-tourism@example.com", 206, "IND-TRM", "SIZE-M", "PS-BTH", "Beit Jala", "ar"),
    # adopts the account created while probing the API (probe@example.com, +970599000901)
    ("SAC", "Salfit Agri Cooperative", "probe@example.com", 901, "IND-AGR", "SIZE-S", "PS-SLT", "Salfit", "en"),
    ("JLH", "Jenin Learning Hub", "hr.jenin-learning@example.com", 208, "IND-EDU", "SIZE-S", "PS-JEN", "Jenin city", "en"),
]


def emp_defs():
    for e in EMPLOYERS:
        yield {"key": e[0], "name": e[1], "email": e[2], "mobile": "+97059900%04d" % e[3], "industry": e[4],
               "size": e[5], "gov": e[6], "locality": e[7], "lang": e[8],
               "companyId": "DEMO-" + e[0], "reg": "REG-DEMO-" + e[0], "vat": "VAT-DEMO-" + e[0]}


def emp_who(e):
    st = STATE["employers"][e["key"]]
    return (e["email"], "EMPLOYER_OWNER", st["ownerId"])


def seed_employers():
    say("== employers")
    for e in emp_defs():
        st = STATE["employers"].setdefault(e["key"], {})
        if st.get("employerId") and st.get("ownerId") and st.get("profile") and AUTH == "stub":
            continue
        if not st.get("employerId"):
            # the adopted probe account has companyId PROBE-1 (name "Probe Co")
            probe = e["email"] == "probe@example.com"
            since = now_marker()
            r = http("POST", "/employers", {
                "companyName": "Probe Co" if probe else e["name"], "email": e["email"], "mobile": e["mobile"],
                "companyId": "PROBE-1" if probe else e["companyId"],
                "registrationNumber": "RPROBE1" if probe else e["reg"],
                "vatNumber": "VPROBE1" if probe else e["vat"], "password": PASSWORD, "preferredLanguage": e["lang"]})
            if r.status == 201:
                st["employerId"] = r.data["employerId"]
                bump("employers")
                if not activate(e["mobile"], since):
                    continue
            else:
                acct = login(e["email"], "EMPLOYER_OWNER")
                if not acct:
                    expect("register employer " + e["name"], r, 201)
                    continue
                say("  %s exists (found by login)" % e["name"])
                found = None
                p = 0
                while found is None:  # find the employer id via the admin list (owner id is the login subject)
                    lr = call("GET", "/admin/employers", ADMIN, params={"page": p, "size": 100})
                    items = (lr.data or {}).get("items", [])
                    for it in items:
                        if it["displayName"] in (e["name"], "Probe Co"):
                            found = it["id"]
                    if not items or found or len(items) < 100:
                        break
                    p += 1
                if not found:
                    FAILURES.append(("employer id for " + e["name"], 0, "not found in /admin/employers"))
                    continue
                st["employerId"] = found
        acct = login(e["email"], "EMPLOYER_OWNER")
        if not acct:
            # employer must be activated first (login impossible otherwise)
            since = now_marker()
            http("POST", "/account-activations/resends", {"mobile": e["mobile"]})
            activate(e["mobile"], since)
            acct = login(e["email"], "EMPLOYER_OWNER")
        if not acct:
            FAILURES.append(("login employer owner " + e["email"], 0, ""))
            continue
        st["ownerId"] = acct["id"]
        STATE["employers"][e["key"]] = st
        save_state()
        who = emp_who(e)
        eid = st["employerId"]
        if not st.get("profile"):
            r = call("PUT", "/employers/%s/registration/step-2" % eid, who, {
                "website": "https://%s.example.com" % e["key"].lower(), "industryCode": e["industry"],
                "companySizeCode": e["size"], "address": {"governorate": e["gov"], "locality": e["locality"], "line": "Example street 10"},
                "description": {"text": "%s is a fully synthetic demo company." % e["name"], "language": "en"}})
            ok = expect("employer %s step-2" % e["key"], r, 200, 204, allow=(409, 422))
            r = call("PUT", "/employers/%s/profile" % eid, who, {
                "name": e["name"], "description": {"text": "%s is a fully synthetic demo company." % e["name"], "language": "en"},
                "industryCode": e["industry"], "companySizeCode": e["size"],
                "address": {"governorate": e["gov"], "locality": e["locality"], "line": "Example street 10"},
                "website": "https://%s.example.com" % e["key"].lower()})
            ok &= expect("employer %s profile" % e["key"], r, 200, 204)
            st["profile"] = ok
            if ok:
                bump("employer profiles")
        save_state()
        say("  employer %s %s (%s)" % (e["key"], st["employerId"], "profile ok" if st.get("profile") else "profile FAILED"))


# verification plan: approve, reject, leave pending (+contact), none (banned later)
VERIFY_PLAN = {"NSH": "approve", "AQM": "approve", "GBC": "approve", "HFI": "approve", "RFT": "approve",
               "BTG": "reject", "SAC": "pending", "JLH": "pending"}


def seed_verification():
    say("== employer verification")
    for e in emp_defs():
        st = STATE["employers"].get(e["key"], {})
        if not st.get("profile") or st.get("verification"):
            continue
        eid = st["employerId"]
        who = emp_who(e)
        # registration already opens a request (409 EMPLOYER_VERIFICATION_OPEN_EXISTS); submit anyway
        r = call("POST", "/employers/%s/verification-requests" % eid, who)
        expect("verification request %s" % e["key"], r, 202, allow=("EMPLOYER_VERIFICATION_OPEN_EXISTS",))
        # the queue entry is built asynchronously from the employer events: wait for it
        for _ in range(30):
            q = call("GET", "/admin/verification-queue/%s" % eid, ADMIN)
            if q.status == 200:
                break
            time.sleep(1)
        plan = VERIFY_PLAN[e["key"]]
        ok = True
        if plan == "approve":
            r = call("POST", "/admin/verification-queue/%s/approval" % eid, ADMIN)
            ok = expect("approve %s" % e["key"], r, 200, 201, 202, 204)
        elif plan == "reject":
            r = call("POST", "/admin/verification-queue/%s/rejection" % eid, ADMIN,
                     {"reason": "Synthetic demo: registration documents are incomplete."})
            ok = expect("reject %s" % e["key"], r, 200, 201, 202, 204)
        elif e["key"] == "SAC":
            r = call("POST", "/admin/verification-queue/%s/contact" % eid, ADMIN,
                     {"note": "Synthetic demo: asked the employer for a trade licence copy."})
            ok = expect("contact %s" % e["key"], r, 200, 201, 202, 204)
        if ok:
            st["verification"] = plan
            bump("verification decisions" if plan != "pending" else "verification pending")
        save_state()
        say("  %s -> %s" % (e["key"], plan if ok else "FAILED"))


# ----------------------------------------------------------------------------- postings

# employer key, occupation, English title, skills, contract, arrangement, governorate, salary(min,max),
# experience(min,max), education, deadline days, plan, language
P = [
    ("NSH", "OCC-SWE", "Senior Java Engineer", ["SK-JAVA", "SK-SQL"], "FULL_TIME", "HYBRID", "PS-NBS", (6500, 9500), (4, 8), "EDU-BSC", 45, "active", "EN"),
    ("NSH", "OCC-FEW", "React Front-end Developer", ["SK-JS", "SK-REACT"], "FULL_TIME", "ONLINE", "PS-RBH", (4500, 7000), (2, 5), "EDU-BSC", 30, "active", "EN"),
    ("NSH", "OCC-DATA", "Data Analyst", ["SK-PY", "SK-SQL"], "FULL_TIME", "HYBRID", "PS-NBS", (4000, 6500), (1, 4), "EDU-BSC", 60, "archived", "EN"),
    ("NSH", "OCC-QA", "QA Engineer", ["SK-JS", "SK-PROBLEM"], "FULL_TIME", "PHYSICAL", "PS-NBS", (3500, 5500), (1, 3), "EDU-BSC", 21, "active", "EN"),
    ("NSH", "OCC-DEVOPS", "DevOps Engineer", ["SK-DOCKER", "SK-PY"], "FULL_TIME", "ONLINE", "PS-JEM", (6000, 9000), (3, 6), "EDU-BSC", 75, "active", "EN"),
    ("NSH", "OCC-SWE", "Junior Software Engineer (internship)", ["SK-JAVA", "SK-TEAM"], "TRAINING", "PHYSICAL", "PS-NBS", (1200, 1800), (0, 1), "EDU-BSC", 14, "draft", "EN"),
    ("NSH", "OCC-PM", "Technical Project Manager", ["SK-PLAN", "SK-LEAD"], "FULL_TIME", "HYBRID", "PS-RBH", (7000, 10000), (5, 10), "EDU-BSC", 90, "active", "EN"),
    ("NSH", "OCC-DATA", "Part-time BI Analyst", ["SK-SQL", "SK-EXCEL"], "PART_TIME", "ONLINE", "PS-NBS", (2000, 3000), (1, 3), "EDU-BSC", 40, "suspend", "EN"),
    ("AQM", "OCC-NUR", "Registered Nurse - Emergency", ["SK-PATIENT", "SK-COMM"], "FULL_TIME", "PHYSICAL", "PS-JEM", (4200, 6000), (2, 6), "EDU-BSC", 30, "active", "EN"),
    ("AQM", "OCC-PHA", "Hospital Pharmacist", ["SK-PATIENT"], "FULL_TIME", "PHYSICAL", "PS-JEM", (5000, 7500), (2, 5), "EDU-BSC", 50, "paused", "EN"),
    ("AQM", "OCC-DOC", "General Practitioner", ["SK-PATIENT", "SK-COMM"], "FULL_TIME", "PHYSICAL", "PS-BTH", (9000, 14000), (3, 10), "EDU-MSC", 100, "active", "EN"),
    ("AQM", "OCC-LAB", "Lab Technician", ["SK-PATIENT", "SK-PROBLEM"], "FULL_TIME", "PHYSICAL", "PS-JEM", (3200, 4800), (1, 3), "EDU-DIP", 35, "suspendreinstate", "EN"),
    ("AQM", "OCC-NUR", "Night-shift Nurse", ["SK-PATIENT"], "PART_TIME", "PHYSICAL", "PS-RBH", (2500, 3500), (1, 3), "EDU-BSC", 25, "active", "EN"),
    ("AQM", "OCC-NUR", "ممرض/ة رعاية منزلية", ["SK-PATIENT", "SK-COMM"], "PROJECT_BASED", "PHYSICAL", "PS-HBN", (3000, 4500), (1, 4), "EDU-DIP", 55, "draft", "AR"),
    ("GBC", "OCC-CIV", "Site Civil Engineer", ["SK-AUTOCAD", "SK-PLAN"], "FULL_TIME", "PHYSICAL", "PS-GZA", (4500, 7000), (3, 8), "EDU-BSC", 45, "active", "EN"),
    ("GBC", "OCC-ARC", "Architect", ["SK-AUTOCAD"], "FULL_TIME", "HYBRID", "PS-DEB", (4800, 7200), (2, 6), "EDU-BSC", 60, "archived", "EN"),
    ("GBC", "OCC-FOR", "Site Foreman", ["SK-PLAN", "SK-TEAM"], "FULL_TIME", "PHYSICAL", "PS-KYS", (3500, 5000), (5, 12), "EDU-DIP", 20, "active", "EN"),
    ("GBC", "OCC-PM", "Construction Project Manager", ["SK-PLAN", "SK-LEAD"], "PROJECT_BASED", "PHYSICAL", "PS-NGZ", (8000, 12000), (6, 12), "EDU-BSC", 80, "paused", "EN"),
    ("GBC", "OCC-CIV", "مهندس مدني - مشروع إسكان", ["SK-AUTOCAD", "SK-PLAN"], "PROJECT_BASED", "PHYSICAL", "PS-RFH", (4200, 6500), (2, 6), "EDU-BSC", 70, "active", "AR"),
    ("HFI", "OCC-FOOD", "Production Line Operator", ["SK-FOODSAFE", "SK-TEAM"], "FULL_TIME", "PHYSICAL", "PS-HBN", (2400, 3200), (0, 2), "EDU-HS", 18, "active", "EN"),
    ("HFI", "OCC-QC", "Quality Control Inspector", ["SK-FOODSAFE", "SK-PROBLEM"], "FULL_TIME", "PHYSICAL", "PS-HBN", (3200, 4500), (2, 5), "EDU-DIP", 40, "active", "EN"),
    ("HFI", "OCC-DRV", "Delivery Driver", ["SK-DRIVE"], "FULL_TIME", "PHYSICAL", "PS-BTH", (2500, 3500), (1, 4), "EDU-HS", 28, "draft", "EN"),
    ("HFI", "OCC-SALES", "Regional Sales Representative", ["SK-SALES", "SK-CS"], "FULL_TIME", "PHYSICAL", "PS-JRH", (3000, 5000), (2, 5), "EDU-BSC", 50, "active", "EN"),
    ("HFI", "OCC-FOOD", "مشغل خط إنتاج - وردية مسائية", ["SK-FOODSAFE"], "PART_TIME", "PHYSICAL", "PS-HBN", (2000, 2800), (0, 2), "EDU-HS", 33, "suspend", "AR"),
    ("RFT", "OCC-ACC", "Junior Accountant", ["SK-BOOK", "SK-EXCEL"], "FULL_TIME", "PHYSICAL", "PS-RBH", (3500, 5000), (1, 3), "EDU-BSC", 30, "active", "EN"),
    ("RFT", "OCC-BNK", "Customer Service Bank Teller", ["SK-CS", "SK-COMM"], "FULL_TIME", "PHYSICAL", "PS-TKM", (3000, 4200), (0, 2), "EDU-BSC", 22, "active", "EN"),
    ("RFT", "OCC-FIN", "Financial Analyst", ["SK-EXCEL", "SK-PLAN"], "FULL_TIME", "HYBRID", "PS-RBH", (6000, 9000), (3, 6), "EDU-MSC", 65, "active", "EN"),
    ("RFT", "OCC-SWE", "Backend Engineer - Payments", ["SK-JAVA", "SK-SQL", "SK-DOCKER"], "FULL_TIME", "HYBRID", "PS-RBH", (7000, 11000), (3, 7), "EDU-BSC", 55, "active", "EN"),
    ("RFT", "OCC-ACC", "محاسب تدقيق مالي", ["SK-BOOK", "SK-EXCEL"], "PROJECT_BASED", "ONLINE", "PS-QQA", (3500, 5500), (2, 5), "EDU-BSC", 38, "draft", "AR"),
    ("RFT", "OCC-DATA", "Data Analyst - Risk", ["SK-PY", "SK-SQL"], "FULL_TIME", "ONLINE", "PS-RBH", (5500, 8000), (2, 5), "EDU-BSC", 42, "active", "EN"),
    ("BTG", "OCC-HOT", "Hotel Receptionist", ["SK-CS", "SK-COMM"], "FULL_TIME", "PHYSICAL", "PS-BTH", (2800, 3800), (0, 2), "EDU-DIP", 26, "active", "EN"),
    ("BTG", "OCC-GUIDE", "Licensed Tour Guide", ["SK-COMM", "SK-TEAM"], "PART_TIME", "PHYSICAL", "PS-BTH", (2000, 3500), (1, 3), "EDU-BSC", 48, "active", "EN"),
    ("BTG", "OCC-SALES", "Travel Sales Agent", ["SK-SALES", "SK-CS"], "FULL_TIME", "PHYSICAL", "PS-JEM", (3000, 4500), (1, 4), "EDU-BSC", 36, "archived", "EN"),
    ("BTG", "OCC-HOT", "موظف استقبال - فندق جريكو", ["SK-CS"], "FULL_TIME", "PHYSICAL", "PS-JRH", (2600, 3600), (0, 2), "EDU-DIP", 31, "remove", "AR"),
    ("SAC", "OCC-AGR", "Agronomist - Olive Groves", ["SK-AGRI", "SK-DRIVE"], "FULL_TIME", "PHYSICAL", "PS-SLT", (3500, 5200), (2, 6), "EDU-BSC", 58, "active", "EN"),
    ("SAC", "OCC-SALES", "Agri Products Sales Rep", ["SK-SALES", "SK-DRIVE"], "FULL_TIME", "PHYSICAL", "PS-QQA", (2800, 4000), (1, 3), "EDU-DIP", 29, "active", "EN"),
    ("SAC", "OCC-DRV", "Harvest Season Driver", ["SK-DRIVE"], "TRAINING", "PHYSICAL", "PS-TBS", (1800, 2400), (0, 1), "EDU-HS", 120, "active", "EN"),
    ("JLH", "OCC-TCH", "Primary School Teacher", ["SK-TEACH", "SK-COMM"], "FULL_TIME", "PHYSICAL", "PS-JEN", (3000, 4200), (1, 5), "EDU-BSC", 52, "active", "EN"),
    ("JLH", "OCC-TCH", "معلم رياضيات", ["SK-TEACH"], "PART_TIME", "PHYSICAL", "PS-JEN", (1800, 2800), (1, 4), "EDU-BSC", 44, "active", "AR"),
    ("JLH", "OCC-HR", "HR Officer", ["SK-HRM", "SK-COMM"], "FULL_TIME", "HYBRID", "PS-NBS", (3500, 5000), (2, 5), "EDU-BSC", 2, "active", "EN"),
]
assert len(P) == 40, len(P)


def posting_body(p):
    emp, occ, title, skills, contract, arr, gov, sal, exp, edu, days, plan, lang = p
    occ_en = dict((o[0], o[2]) for o in OCCUPATIONS)[occ]
    if lang == "AR":
        summary = "وظيفة تجريبية اصطناعية بالكامل: %s. لا تمثل شاغرا حقيقيا." % title
    else:
        summary = "Synthetic demo posting for %s (%s). Not a real vacancy." % (title, occ_en)
    body = {
        "title": title, "titleLanguage": lang, "summary": summary, "summaryLanguage": lang, "occupationCode": occ,
        "requiredSkills": [{"skillCode": s, "importance": "REQUIRED" if i == 0 else "PREFERRED"} for i, s in enumerate(skills)],
        "contractType": contract, "educationLevel": edu, "experienceMin": exp[0], "experienceMax": exp[1],
        "workArrangement": arr, "headcount": 1 + (len(title) % 3),
        "languageRequirements": [{"language": "AR", "levelCode": "NATIVE"}, {"language": "EN", "levelCode": "INTERMEDIATE"}],
        "salaryMin": sal[0], "salaryMax": sal[1], "salaryCurrency": "ILS",
        "deadline": (TODAY + dt.timedelta(days=days)).isoformat(), "autoClose": True, "visibility": "PUBLIC",
        "genderRequirement": "ANY",
    }
    if arr != "ONLINE":  # an online job must have no location
        body["governorate"] = gov
    return body


def pkey(p):
    return "%s:%s" % (p[0], p[2])


def employer_by_key(k):
    return next(e for e in emp_defs() if e["key"] == k)


def seed_postings():
    say("== job postings")
    for p in P:
        key = pkey(p)
        st = STATE["postings"].get(key, {})
        if st.get("done"):
            continue
        e = employer_by_key(p[0])
        est = STATE["employers"].get(p[0], {})
        if not est.get("profile"):
            continue
        who = emp_who(e)
        if not st.get("id"):
            # find by title among the employer's postings (state lost / earlier partial run)
            lr = call("GET", "/job-postings", who, params={"size": 100})
            for it in (lr.data or {}).get("items", []):
                if it.get("title") == p[2]:
                    st["id"] = it["id"]
                    st["status"] = it.get("status")
                    say("  found existing %s (%s)" % (p[2], st["status"]))
            if not st.get("id"):
                r = call("POST", "/job-postings", who, posting_body(p))
                if not expect("create posting " + key, r, 201):
                    continue
                st["id"] = r.data["id"]
                st["status"] = r.data.get("status", "DRAFT")
                bump("job postings")
            STATE["postings"][key] = st
            save_state()
        pid = st["id"]
        plan = p[11]
        status = st.get("status") or "DRAFT"
        ok = True
        if plan != "draft" and status == "DRAFT":
            r = call("POST", "/job-postings/%s/publish" % pid, who)
            ok = expect("publish " + key, r, 200)
            status = (r.data or {}).get("status", status) if ok else status
            if ok:
                bump("job postings published")
        if ok and plan == "paused" and status == "ACTIVE":
            r = call("POST", "/job-postings/%s/pause" % pid, who)
            ok = expect("pause " + key, r, 200)
            status = "PAUSED" if ok else status
        if ok and plan == "archived" and status in ("ACTIVE", "PAUSED"):
            r = call("POST", "/job-postings/%s/archive" % pid, who)
            if not expect("archive " + key, r, 200, allow=(409, 422)):
                r2 = call("POST", "/job-postings/%s/pause" % pid, who)
                r = call("POST", "/job-postings/%s/archive" % pid, who)
                ok = expect("archive (after pause) " + key, r, 200)
            status = "ARCHIVED" if ok else status
        st["status"] = status
        st["done"] = ok
        STATE["postings"][key] = st
        save_state()
        say("  %-6s %-45s %s" % (p[0], p[2][:45], status))


def seed_moderation():
    say("== moderation cases")
    for p in P:
        plan = p[11]
        if plan not in ("suspend", "suspendreinstate", "remove"):
            continue
        key = pkey(p)
        st = STATE["postings"].get(key, {})
        if not st.get("id") or st.get("moderated"):
            continue
        pid = st["id"]
        steps = {"suspend": [("SUSPEND", "POLICY_VIOLATION")],
                 "suspendreinstate": [("SUSPEND", "MISLEADING_OR_FRAUDULENT"), ("REINSTATE", None)],
                 "remove": [("REMOVE", "INAPPROPRIATE_CONTENT")]}[plan]
        ok = True
        for decision, reason in steps:
            body = {"jobPostingId": pid, "decision": decision, "reason": "Synthetic demo moderation: " + decision.lower()}
            if reason:
                body["reasonCode"] = reason
            r = call("POST", "/admin/moderation-cases", ADMIN, body)
            ok &= expect("moderation %s %s" % (decision, key), r, 201)
            if not ok:
                break
            bump("moderation cases")
        if ok:
            st["moderated"] = plan
            save_state()
            say("  %s -> %s" % (p[2], plan))


# ----------------------------------------------------------------------------- applications

# every 6-step cycle: leave SUBMITTED, open (VIEWED), SHORTLISTED, REJECTED, HIRED, withdrawn
OUTCOMES = ["submitted", "viewed", "shortlisted", "rejected", "hired", "withdrawn"]


def plan_applications():
    """30 deterministic (seeker, posting) pairs over postings that are published and active."""
    pool = [p for p in P if p[11] in ("active", "suspendreinstate") and p[0] in ("NSH", "AQM", "GBC", "HFI", "RFT")]
    pairs, used = [], set()
    i = 0
    n = 0
    while len(pairs) < 30 and n < 500:
        s = SEEKERS[(i * 4 + i // 3) % len(SEEKERS)]
        p = pool[(i * 5 + i // 4) % len(pool)]
        i += 1
        n += 1
        k = (s[2], pkey(p))
        if k in used:
            continue
        used.add(k)
        pairs.append((s, p))
    return pairs


def seed_applications():
    say("== applications")
    seekers = {d["email"][:-12]: d for d in seeker_defs()}  # strip @example.com
    for idx, (s, p) in enumerate(plan_applications()):
        d = seekers[s[2]]
        key = "%s>%s" % (d["email"], pkey(p))
        st = STATE["applications"].get(key, {})
        if st.get("done"):
            continue
        pst = STATE["postings"].get(pkey(p), {})
        sst = STATE["seekers"].get(d["email"], {})
        if not pst.get("id") or not sst.get("profile"):
            continue
        plan = OUTCOMES[idx % len(OUTCOMES)]
        who_s = seeker_who(d)
        who_e = emp_who(employer_by_key(p[0]))
        if not st.get("id"):
            r = call("POST", "/job-seekers/me/applications", who_s, {"jobPostingId": pst["id"]})
            if r.status == 201:
                st["id"] = r.data["applicationId"]
                bump("applications")
            elif r.status == 409:
                # already applied in an earlier run: find it in my applications
                lr = call("GET", "/job-seekers/me/applications", who_s, params={"size": 100})
                for it in (lr.data or {}).get("items", []):
                    if it.get("jobPostingId") == pst["id"]:
                        st["id"] = it.get("applicationId") or it.get("id")
                if not st.get("id"):
                    FAILURES.append(("apply " + key, 409, r.brief()))
                    continue
            else:
                expect("apply " + key, r, 201)
                continue
            STATE["applications"][key] = st
            save_state()
        aid = st["id"]
        ok = True
        cur = st.get("status", "SUBMITTED")
        real = call("GET", "/job-seekers/me/applications/%s" % aid, who_s)
        if real.status == 200 and isinstance(real.data, dict) and real.data.get("status"):
            cur = real.data["status"]
        if plan == "withdrawn" and cur == "SUBMITTED":
            r = call("POST", "/job-seekers/me/applications/%s/withdrawal" % aid, who_s)
            ok = expect("withdraw " + key, r, 200, 202, 204)
            cur = "WITHDRAWN" if ok else cur
        elif plan in ("viewed", "shortlisted", "hired") and cur == "SUBMITTED":
            r = call("POST", "/employer-applications/%s/open" % aid, who_e)
            ok = expect("open " + key, r, 200, 204)
            cur = "VIEWED" if ok else cur
        if ok and plan in ("shortlisted", "hired") and cur == "VIEWED":
            r = call("PUT", "/employer-applications/%s/status" % aid, who_e, {"status": "SHORTLISTED"})
            ok = expect("shortlist " + key, r, 200, 204)
            cur = "SHORTLISTED" if ok else cur
        if ok and plan == "hired" and cur == "SHORTLISTED":
            r = call("PUT", "/employer-applications/%s/status" % aid, who_e, {"status": "HIRED"})
            ok = expect("hire " + key, r, 200, 204)
            cur = "HIRED" if ok else cur
        if ok and plan == "rejected" and cur == "SUBMITTED":
            r = call("PUT", "/employer-applications/%s/status" % aid, who_e, {"status": "REJECTED"})
            ok = expect("reject " + key, r, 200, 204)
            cur = "REJECTED" if ok else cur
        st["status"] = cur
        st["done"] = ok
        STATE["applications"][key] = st
        save_state()
        say("  %-18s -> %-38s %s" % (s[2], p[2][:38], cur))


# ----------------------------------------------------------------------------- saved searches, saved jobs

SEARCHES = [
    ("Java jobs in Ramallah", {"skills": ["SK-JAVA"], "governorates": ["PS-RBH"]}, True, "IMMEDIATE"),
    ("IT full-time", {"sectors": ["IND-ICT"], "contractTypes": ["FULL_TIME"]}, True, "DIGEST"),
    ("Healthcare in Jerusalem", {"sectors": ["IND-HLT"], "governorates": ["PS-JEM"]}, False, "DIGEST"),
    ("Remote or part-time", {"contractTypes": ["PART_TIME"]}, True, "IMMEDIATE"),
    ("Engineer", {"keywords": "engineer"}, False, "DIGEST"),
    ("Construction", {"sectors": ["IND-CON"]}, True, "DIGEST"),
]


def seed_saved():
    say("== saved searches and interested lists")
    # postings that are open and whose employer is neither banned nor deactivated (see seed_admin_actions)
    active_pids = [STATE["postings"][pkey(p)]["id"] for p in P
                   if p[11] in ("active", "suspendreinstate") and p[0] not in ("BTG", "JLH")
                   and STATE["postings"].get(pkey(p), {}).get("id")]
    for i, d in enumerate(seeker_defs()):
        sst = STATE["seekers"].get(d["email"], {})
        if not sst.get("profile"):
            continue
        who = seeker_who(d)
        if i < 9:
            name, crit, alert, delivery = SEARCHES[i % len(SEARCHES)]
            key = "%s|%s" % (d["email"], name)
            if key not in STATE["saved_searches"]:
                existing = call("GET", "/saved-searches", who)
                names = {x.get("name") for x in (existing.data if isinstance(existing.data, list) else (existing.data or {}).get("items", []))}
                if name in names:
                    STATE["saved_searches"][key] = "existing"
                else:
                    r = call("POST", "/saved-searches", who, {"name": name, "criteria": crit, "alertEnabled": alert, "alertDelivery": delivery})
                    if expect("saved search " + key, r, 201):
                        STATE["saved_searches"][key] = (r.data or {}).get("id", "created")
                        bump("saved searches")
        if i < 11 and active_pids:
            lr = call("GET", "/interested-list", who)
            items = lr.data if isinstance(lr.data, list) else (lr.data or {}).get("items", [])
            have = {x.get("jobPostingId") or x.get("id") for x in items}
            for k in range(2 + i % 3):
                pid = active_pids[(i * 3 + k * 7) % len(active_pids)]
                key = "%s|%s" % (d["email"], pid)
                if pid in have or key in STATE["saved_jobs"]:
                    STATE["saved_jobs"][key] = True
                    continue
                r = call("POST", "/interested-list/jobs/%s/toggle" % pid, who)
                if expect("save job " + key, r, 200, allow=("JOB_DISCOVERY_JOB_NOT_AVAILABLE",)):
                    STATE["saved_jobs"][key] = True
                    bump("saved jobs")
        save_state()


# ----------------------------------------------------------------------------- admin account actions


def seed_admin_actions():
    say("== admin account actions (ban / deactivate)")
    flags = STATE["flags"]
    plan = [("JLH", "ban", "/admin/employers/%s/ban", "Synthetic demo: repeated policy violations."),
            ("BTG", "deactivate", "/admin/employers/%s/deactivation", "Synthetic demo: company asked to close the account.")]
    for key, flag, path, reason in plan:
        if flags.get("employer_" + flag):
            continue
        eid = STATE["employers"].get(key, {}).get("employerId")
        if not eid:
            continue
        r = call("POST", path % eid, ADMIN, {"reason": reason})
        if expect("%s %s" % (flag, key), r, 200, 201, 202, 204):
            flags["employer_" + flag] = key
            bump("employers " + flag + ("ned" if flag == "ban" else "d"))
            say("  %s %s" % (flag, key))
    # one job seeker deactivated by an admin
    if not flags.get("seeker_deactivated"):
        d = list(seeker_defs())[-1]
        sid = STATE["seekers"].get(d["email"], {}).get("id")
        if sid:
            r = call("POST", "/admin/job-seekers/%s/deactivation" % sid, ADMIN, {"reason": "Synthetic demo: inactive account."})
            if expect("deactivate seeker", r, 200, 201, 202, 204):
                flags["seeker_deactivated"] = d["email"]
                bump("seekers deactivated")
                say("  deactivated seeker %s" % d["email"])
    save_state()


# ----------------------------------------------------------------------------- verification of results


def total_of(data):
    if isinstance(data, dict):
        for k in ("totalItems", "total", "totalElements"):
            if k in data:
                return data[k]
        if "items" in data:
            return len(data["items"])
    if isinstance(data, list):
        return len(data)
    return "?"


def wait_for_index(seconds=60):
    say("== waiting for the OpenSearch projection (job-listings), up to %ds" % seconds)
    deadline = time.time() + seconds
    r = None
    while time.time() < deadline:
        r = http("GET", "/job-listings", params={"size": 5})
        if r.status == 200 and total_of(r.data) not in (0, "?"):
            say("  job-listings total = %s" % total_of(r.data))
            return True
        time.sleep(3)
    say("  job-listings still empty/failed after %ds: %s %s" % (seconds, r.status if r else "-", r.brief() if r else ""))
    return False


def verify():
    say("== verification")
    rows = []
    first_emp = employer_by_key("NSH")
    seeker = list(seeker_defs())[0]
    checks = [
        ("GET /job-listings (guest)", lambda: http("GET", "/job-listings", params={"size": 5})),
        ("GET /homepage-jobs (guest)", lambda: http("GET", "/homepage-jobs", params={"limit": 10})),
        ("GET /admin/employers", lambda: call("GET", "/admin/employers", ADMIN, params={"size": 100})),
        ("GET /admin/job-postings", lambda: call("GET", "/admin/job-postings", ADMIN, params={"size": 100})),
        ("GET /admin/job-seekers", lambda: call("GET", "/admin/job-seekers", ADMIN, params={"size": 100})),
        ("GET /admin/audit-entries", lambda: call("GET", "/admin/audit-entries", ADMIN, params={"size": 100})),
        ("GET /admin/follow-ups", lambda: call("GET", "/admin/follow-ups", ADMIN, params={"size": 100})),
        ("GET /admin/verification-queue", lambda: call("GET", "/admin/verification-queue", ADMIN, params={"size": 100})),
        ("GET /job-postings (%s owner)" % first_emp["key"], lambda: call("GET", "/job-postings", emp_who(first_emp), params={"size": 100})),
        ("GET /employer-applications (%s owner)" % first_emp["key"], lambda: call("GET", "/employer-applications", emp_who(first_emp), params={"size": 100})),
        ("GET /job-seekers/me/applications (%s)" % seeker["email"].split("@")[0], lambda: call("GET", "/job-seekers/me/applications", seeker_who(seeker), params={"size": 100})),
        ("GET /notifications (%s)" % seeker["email"].split("@")[0], lambda: call("GET", "/notifications", seeker_who(seeker), params={"size": 100})),
        ("GET /saved-searches (%s)" % seeker["email"].split("@")[0], lambda: call("GET", "/saved-searches", seeker_who(seeker))),
        ("GET /interested-list (%s)" % seeker["email"].split("@")[0], lambda: call("GET", "/interested-list", seeker_who(seeker))),
    ]
    for name, fn in checks:
        try:
            r = fn()
        except Exception as ex:  # a missing identity (e.g. employer never created) must not hide the table
            rows.append((name, "ERR", str(ex)[:40]))
            continue
        extra = ""
        if name.startswith("GET /homepage-jobs") and isinstance(r.data, dict):
            extra = " ".join("%s=%d" % (k, len(v)) for k, v in r.data.items() if isinstance(v, list))
        rows.append((name, r.status, "%s %s" % (total_of(r.data), extra)))
    w = max(len(r[0]) for r in rows)
    say("")
    say("%-*s  %-6s %s" % (w, "endpoint", "status", "count"))
    for name, status, count in rows:
        say("%-*s  %-6s %s" % (w, name, status, count))
    return rows


def main():
    say("seeding %s (AUTH=%s)" % (BASE_URL, AUTH))
    h = http("GET", "/job-filter-values")
    if h.status != 200:
        sys.exit("backend not reachable / not healthy: %s %s" % (h.status, h.brief()))
    seed_taxonomy()
    seed_seekers()
    seed_employers()
    seed_seeker_profiles()
    seed_verification()
    seed_postings()
    seed_moderation()
    seed_applications()
    seed_saved()
    seed_admin_actions()
    wait_for_index()
    verify()
    say("")
    say("created in this run: %s" % (json.dumps(CREATED, sort_keys=True) if CREATED else "nothing (all present)"))
    if FAILURES:
        say("FAILURES (%d):" % len(FAILURES))
        for what, status, brief in FAILURES:
            say("  - %s [%s] %s" % (what, status, brief))
    if SERVER_ERRORS:
        say("5xx RESPONSES (%d):" % len(SERVER_ERRORS))
        for what, status, brief in SERVER_ERRORS:
            say("  - %s [%s] %s" % (what, status, brief))
    save_state()
    return 1 if (FAILURES or SERVER_ERRORS) else 0


if __name__ == "__main__":
    sys.exit(main())
