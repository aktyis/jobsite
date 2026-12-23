# JobSite web UI

Angular 22 front end for the JobSite REST API. It is built on the open-source
[spartan-admin-dashboard](https://github.com/Oussemasahbeni/spartan-admin-dashboard) template: standalone
components, signals, `OnPush`, Spartan/HLM components (vendored in `src/app/libs`), Tailwind 4, Transloco i18n.

## Run

```bash
corepack pnpm install
corepack pnpm start          # http://localhost:4200
corepack pnpm exec ng build
corepack pnpm exec ng lint
corepack pnpm exec ng test --watch=false
```

The dev server proxies `/api` and `/v3` to the backend on `http://localhost:8080` (`proxy.conf.json`), so start the
JobSite API first (`docker compose`, project `jobsite-local`).

## Areas and routes

| Area | Routes | Access | Data |
| --- | --- | --- | --- |
| Public | `/home`, `/jobs`, `/jobs/:id`, `/news`, `/news/:slug`, `/help`, `/help/:ref`, `/taxonomy` | anyone | **real API** |
| Auth | `/login`, `/signup`, `/reset-password`, `/two-step-verification` | anyone | login is mock, sign-up calls `POST /api/v1/job-seekers` |
| Job seeker | `/seeker`, `/seeker/profile`, `/seeker/applications`, `/seeker/saved-searches`, `/seeker/notifications` | `JOB_SEEKER` | mock (switchable) |
| Admin | `/admin/**` | `ADMIN` | see `features/admin` |
| Employer | `/employer/**` | `EMPLOYER` | see `features/employer` |

## Mock login

There is no Keycloak in the local setup, so login is mocked (`src/app/core/auth`). The login page offers one-click
demo users (admin, job seeker, employer; `admin@jobsite.test`, `seeker@jobsite.test`, `employer@jobsite.test`, any
password). The session is a signal mirrored to `localStorage` (`jobsite.session`). `roleGuard('ADMIN' | 'JOB_SEEKER'
| 'EMPLOYER')` protects the role areas; logged-in users land on their role's home.

## API access

* `core/api/schema.d.ts` is generated from `core/api/openapi.json`; `Schemas['X']` (from `core/api/types.ts`) gives
  request/DTO types. The contract types most **responses** as a bare `object`, so response shapes are hand-written in
  `core/api/models.ts`, mirroring the backend DTO records.
* `core/api/api-client.ts`: `ApiClient` (typed HttpClient wrapper, `/api/v1` base) maps RFC 7807 `problem+json`
  errors to `ApiError`; `errorMessage(err)` returns the problem `detail` for display.
* `USE_MOCK_API` (`core/api/api-config.ts`, default `true`) switches the seeker area between `SeekerMockApi` and
  `SeekerHttpApi` (`features/seeker/data`). Public pages never use mocks.
* Content (news, help, jobs) is requested in the UI language (`lang=EN|AR`); articles are rendered with the
  direction of their own language, so Arabic content is RTL even in the English UI.

## i18n

English and Arabic (RTL) only. Global keys: `public/i18n/{en,ar}.json` (`nav`, `public`, `seeker`, ...); auth and
system pages use the Transloco scopes in `public/i18n/auth` and `public/i18n/system`.
