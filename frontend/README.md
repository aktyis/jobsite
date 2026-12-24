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
| Auth | `/login`, `/signup`, `/reset-password`, `/two-step-verification` | anyone | login is mock or live (see Modes), sign-up calls `POST /api/v1/job-seekers` |
| Job seeker | `/seeker`, `/seeker/profile`, `/seeker/applications`, `/seeker/saved-searches`, `/seeker/notifications` | `JOB_SEEKER` | mock or live |
| Admin | `/admin/**` | `ADMIN` | see `features/admin` |
| Employer | `/employer/**` | `EMPLOYER` | see `features/employer` |

## Modes: mock and live

The UI runs in one of two modes, chosen at runtime by the `jobsite.mode` flag in `localStorage` (`mock` | `real`,
default `mock`). Use the **Data: Mock | Live API** toggle (header, and on the login page); switching logs you out
(both session stores are cleared, `DELETE /sessions/current` is sent best effort) and reloads the page.

| Flag (`localStorage`) | Values | Effect |
| --- | --- | --- |
| `jobsite.mode` | `mock` (default) / `real` | `USE_MOCK_API` is `true` in `mock`, so the seeker, employer and admin services use their in-memory mock; `real` uses the Http services against `/api/v1` with the Keycloak bearer token. |
| `jobsite.syntheticJobs` | `on` / `off` | Public synthetic-jobs fallback (`features/public/data/public-api.ts`). Default `on` in mock mode and `off` in real mode, where the public job pages show the real published jobs. Switchable in the toggle ("Synthetic jobs: on/off"). |
| `jobsite.session` (localStorage) | mock user | Mock session (mock mode only). |
| `jobsite.api-session` (**sessionStorage**) | `{accessToken, expiresAt, user, idleExpiresAt, warnAt}` | Live session (real mode only; never in localStorage). |

### Mock mode (default)

Login is mocked (`core/auth/auth-service.ts`): one-click demo users (`admin@jobsite.test`, `seeker@jobsite.test`,
`employer@jobsite.test`, any password) and the "View as" role switcher. `roleGuard('ADMIN' | 'JOB_SEEKER' |
'EMPLOYER')` protects the role areas.

### Live mode

* `AuthService` keeps the same surface (`user()`, `role()`, `hasRole`, `isAuthenticated`, `logout`); in real mode it
  delegates to `ApiSession` (`core/auth/api-session.ts`): `POST /sessions`, then the MFA step if needed
  (`/sessions/mfa-verifications`, or first-login enrollment `/sessions/mfa-enrollments` + `/confirmations`; the UI
  shows the manual-entry secret and the otpauth URI), then `GET /sessions/current`.
* API roles map to the UI area: `ADMIN`, `VERIFICATION_OFFICER`, `CONTENT_EDITOR`, `MATCHING_POLICY_OWNER` -> `/admin`;
  `EMPLOYER_OWNER`, `EMPLOYER_RECRUITER` -> `/employer`; `JOB_SEEKER` -> `/seeker`. Accounts with no area (e.g.
  `PARTNER`) are signed out with a message. `SessionUser.role` is the area, `SessionUser.roles` the API roles;
  `hasRole()` accepts either. The display name is the login name (the session endpoint does not return a name).
* `authInterceptor` (`core/auth/auth-interceptor.ts`) adds `Authorization: Bearer` only to `/api/` URLs, only in real
  mode and only when a token exists. A 401 with `IDENTITY_ACCESS_SESSION_EXPIRED` or `COMMON_UNAUTHENTICATED` clears
  the session and goes to `/login?returnUrl=`.
* Idle session: on user activity, once `warnAt` has passed, `POST /sessions/current/extensions` is sent (at most once
  a minute); a timer signs out when `idleExpiresAt` passes.
* Demo-user buttons and the "View as" switcher are hidden in real mode; the login page lists the seeded e-mails.

Start the backend with Keycloak: `docker compose -f docker-compose.yml -f docker-compose.keycloak.yml up -d` (repo
root, project `jobsite-local`), then open the UI, switch to **Live API** and sign in. Local dev accounts only, password
`Demo#12345`:

* job seekers: `omar.haddad@example.com`, `ahmad.saleh@example.com`, `layla.khoury@example.com`, ...
* employer owners: `hr.nablus-software@example.com`, `hr.hebron-food@example.com`
* admin: `admin@jobsite.local` (staff: first login shows the MFA enrollment step; afterwards it asks for the code only)

The admin's TOTP secret is stored on the dev machine only, in `infra/seed/.admin-totp-secret`. Print the current code
with `python3 infra/keycloak/totp.py "$(cat infra/seed/.admin-totp-secret)"`.

## API access

* `core/api/schema.d.ts` is generated from `core/api/openapi.json`; `Schemas['X']` (from `core/api/types.ts`) gives
  request/DTO types. The contract types most **responses** as a bare `object`, so response shapes are hand-written in
  `core/api/models.ts`, mirroring the backend DTO records.
* `core/api/api-client.ts`: `ApiClient` (typed HttpClient wrapper, `/api/v1` base) maps RFC 7807 `problem+json`
  errors to `ApiError`; `errorMessage(err)` returns the problem `detail` for display.
* `USE_MOCK_API` (`core/api/api-config.ts`) follows the runtime mode (`mock` => `true`) and switches the seeker,
  employer and admin areas between their mock and Http services. Public pages always call the real API.
* Content (news, help, jobs) is requested in the UI language (`lang=EN|AR`); articles are rendered with the
  direction of their own language, so Arabic content is RTL even in the English UI.

## i18n

English and Arabic (RTL) only. Global keys: `public/i18n/{en,ar}.json` (`nav`, `public`, `seeker`, ...); auth and
system pages use the Transloco scopes in `public/i18n/auth` and `public/i18n/system`.
