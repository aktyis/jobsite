# Synthetic seed data via the real REST API

`seed-via-api.py` fills the **local dev** JobSite backend (stub security mode) with fully synthetic data by
calling the public REST API only (no SQL). Python 3 standard library only.

```bash
python3 infra/seed/seed-via-api.py                 # stub mode, http://localhost:8080
BASE_URL=http://localhost:8080 AUTH=stub python3 infra/seed/seed-via-api.py
AUTH=bearer ADMIN_TOKEN=<admin access token> python3 infra/seed/seed-via-api.py   # real login later
```

| env | meaning |
|---|---|
| `BASE_URL` | backend, default `http://localhost:8080` |
| `AUTH` | `stub` (default, `X-Stub-User: <id>;roles=...;mfa=true`) or `bearer` (`Authorization: Bearer`) |
| `ADMIN_ID` | stub mode: id used in the admin header (any UUID, default `00000000-0000-4000-8000-00000000ad01`) |
| `ADMIN_TOKEN` | bearer mode: ADMIN access token (MFA done). Seekers/employers log in with `POST /sessions` themselves |
| `APP_CONTAINER` | container whose log has `[stub SMS] activation code for ***NNN (EN): 123456` (default `jobsite-local-app-1`) |
| `ACTIVATION_SOURCE` | `docker` (default, scrapes `docker logs`) or `none` (accounts assumed active) |

All accounts: `@example.com` e-mail, phones `+97059900xxxx`, password `Demo#12345`.
Seekers `omar.haddad@example.com` ... (15, five with Arabic names); employer owners `hr.<company>@example.com`
(8; `probe@example.com` is the owner of "Salfit Agri Cooperative").

## What it seeds (in order)
1. Taxonomy (admin change set, then `POST /taxonomy-releases`): 10 industries (= job "sectors"), 5 education levels,
   4 company sizes, 25 occupations, 22 skills, 3 training programs. Needed because a fresh DB only has governorates.
2. 15 job seekers: register, activate (code scraped from the app log), profile sections (education, skills,
   experience, address, bio, training/salary for some), preferences, onboarding level 2.
3. 8 employers: register, activate, step 2 + profile. Verification: the request is opened by registration
   (`POST /verification-requests` answers 409 "open exists", tolerated); admin approves 5, rejects 1, contacts 1, leaves 1 pending.
4. 40 job postings (EN and AR titles, all 16 governorates mixed, 4 contract types, deadlines 2..120 days):
   ACTIVE / DRAFT / PAUSED / ARCHIVED, plus moderation cases (SUSPEND x2, SUSPEND+REINSTATE, REMOVE).
5. 30 applications with status changes (submitted, viewed, shortlisted, rejected, hired, withdrawn).
6. Saved searches, interested-list ("saved jobs"); notifications and audit entries come as side effects.
7. Admin: ban 1 employer, deactivate 1 employer, deactivate 1 job seeker.
8. Polls `GET /job-listings` up to 60 s (OpenSearch projection) and prints a verification table.

## Idempotency
Reads first and skips what exists: state file `infra/seed/.seed-state.json` (ids created), login by e-mail when the
state was lost, taxonomy lookups, the employer's own posting list by title, `409` on duplicate applications.
Re-running creates nothing (`created in this run: nothing (all present)`). Delete the state file only together
with a DB reset. Exit code is 1 if any call failed or returned 5xx (printed at the end).

## Known limits
* `featured` in `GET /homepage-jobs` stays empty: it comes from the CMS (Strapi) editorial list, not from the API.
* `GET /admin/follow-ups` stays empty: none of the admin actions used here creates a follow-up row.
* The three UI demo ids (`00000000-0000-4000-8000-00000000000{1,2,3}`) cannot be created: account ids are server-generated.
* Banned / deactivated employer owners cannot log in any more; in stub mode the script keeps working from the state file.
