# JobSite operations runbook (release candidate)

Scope: the single Spring Boot host (`src/host`) with all 15 modules, PostgreSQL and OpenSearch. Facts below come from `docker-compose.yml`, `src/host/src/main/resources/application*.yml`, the `@ConfigurationProperties` classes, `scripts/gate.sh` and `build/questions.md`. Anything not checked against code or config is marked "UNVERIFIED".

## 1. Build and run

Requirements: JDK 21 (the Gradle daemon is pinned by `gradle/gradle-daemon-jvm.properties`), Docker. Gradle never writes into `build/` (pipeline state); its output goes to `out/<project>/`.

Full stack in containers (postgres, opensearch, app):

    ./gradlew :host:bootJar
    docker compose up -d --build

The app image (`src/host/Dockerfile`) is `eclipse-temurin:21-jre` plus Tesseract OCR (Arabic and English data), runs as a non-root user (uid 10001), starts with profile `docker`, listens on 8080 and copies `out/host/libs/jobsite-host.jar`. The jar must exist before `docker compose build`.

Infrastructure only, host from Gradle (profile `local`, the default for bootRun):

    docker compose up -d postgres opensearch
    ./gradlew :host:bootRun

Compose profile `full` adds Keycloak (host port 8180) and MinIO (9000, console 9001). Neither is used by the application in Phase 1 (storage is a local filesystem store, identity provider is a stub in the developer profiles).

Host ports are overridable when the defaults are taken: `POSTGRES_PORT` (5432), `OPENSEARCH_PORT` (9200), `APP_PORT` (8080), and for profile `full` `MINIO_PORT`, `MINIO_CONSOLE_PORT`. Use `COMPOSE_PROJECT_NAME` (or `-p`) to run a second stack next to the first; the file sets `name: jobsite`, so the environment variable or `-p` is needed for a separate project.

Spring profiles: `local` (host on the developer machine), `docker` (the app container), `it` (integration and system tests, datasource from Testcontainers). All three set `jobsite.security.mode=stub` and `jobsite.adapters.identity-provider=stub`; they are developer profiles. There is no `application-prod.yml` in the repository (verified). Any other profile gets the base `application.yml` defaults: `security.mode=oidc`, `identity-provider=keycloak`, actuator on a separate management port.

Flyway: the global Flyway auto-run is disabled; each module migrates its own schema (identity_access, taxonomy, document_language, job_seeker_profile, employer, content, job_posting, partner_integration, cv_job_analysis, activity_tracking, matching, application_tracking, job_discovery, back_office, notification). Every module schema has its own `outbox` and `inbox` tables and its own `flyway_schema_history`.

## 2. Environment variables and secrets

Secrets come from the environment only. Never commit them. The values in `docker-compose.yml` (`jobsite`/`jobsite` database credentials, the dev HMAC default, the Keycloak and MinIO passwords) are local-only.

| Variable | Used for | Notes |
|---|---|---|
| `JOBSITE_NOTIFICATION_HMAC_SECRET` | HMAC of notification unsubscribe tokens (`jobsite.notification.unsubscribe.hmac-secret`) | No default. Startup fails outside the profiles local, docker and it when blank. In those profiles a blank value generates a random secret per start, so old unsubscribe links stop working after a restart. Docker compose does not set it. |
| `JOBSITE_NOTIFICATION_UNSUBSCRIBE_BASE_URL` | Base of unsubscribe links | Default `http://localhost:3000`. |
| `JOBSITE_DOCUMENT_HMAC_SECRET` | HMAC of signed document URLs (BC-03) | No default in base config. The docker profile has no fallback, so the container fails at startup without it; compose supplies a dev-only value. Local and it profiles have a dev value. |
| `spring.datasource.url/username/password` | PostgreSQL | Hard-coded for local and docker profiles (`jobsite`/`jobsite`, database `jobsite`). No other profile defines a datasource, so a real deployment must set `SPRING_DATASOURCE_URL`, `SPRING_DATASOURCE_USERNAME`, `SPRING_DATASOURCE_PASSWORD` (standard Spring relaxed binding; the exact deployment mechanism is UNVERIFIED). |
| `JOBSITE_BOOTSTRAP_ADMIN_EMAIL`, `JOBSITE_BOOTSTRAP_ADMIN_MOBILE` | Bootstrap admin of BC-01 | Empty in base config. Developer profiles default to `admin@jobsite.local` and `+970599000001`. What the bootstrap does with empty values in a non-developer profile is UNVERIFIED. |
| `JOBSITE_OIDC_ISSUER_URI` | OIDC resource server issuer | Named only in a comment in `application.yml`; the actual property is `spring.security.oauth2.resourceserver.jwt.issuer-uri` (required when `jobsite.security.mode=oidc`). Whether the `JOBSITE_` name is bound anywhere is UNVERIFIED. |
| `JOBSITE_KEYCLOAK_URL`, `JOBSITE_KEYCLOAK_REALM` (default `jobsite`), `JOBSITE_KEYCLOAK_CLIENT_ID` (default `jobsite-iam`), `JOBSITE_KEYCLOAK_CLIENT_SECRET` | Keycloak admin client of BC-01 | Empty by default; needed when `jobsite.adapters.identity-provider=keycloak`. |
| `JOBSITE_PUBLIC_BASE_URL` | Public base URL (BC-01, BC-03, BC-06) | Default `http://localhost:8080`. The content module refuses a localhost URL under profile `prod`. |
| `JOBSITE_STORAGE_ROOT` | Document store root | Default `./data/documents` (docker profile: `/tmp/jobsite-documents`, which is ephemeral inside the container). |
| `JOBSITE_OPENSEARCH_USERNAME`, `_PASSWORD`, `_API_KEY`, `_TRUSTSTORE_PATH`, `_TRUSTSTORE_PASSWORD` | OpenSearch client auth and TLS | All empty by default (plain HTTP dev cluster). |
| `JOBSITE_CONTENT_READER` | `stub` (default) or `cms` | With `cms` set `JOBSITE_CMS_BASE_URL`, `JOBSITE_CMS_API_TOKEN`, `JOBSITE_CMS_WEBHOOK_SECRET` (at least 16 bytes). |
| `MANAGEMENT_PORT` | Actuator port | Default 8081. |
| `SPRING_PROFILES_ACTIVE` | Active profile | `docker` in the image. |

The OpenSearch URL is `jobsite.opensearch.url` (default `http://localhost:9200`; docker profile `http://opensearch:9200`; local profile uses `OPENSEARCH_PORT`).

### 2a. Keycloak identity provider (jobsite.adapters.identity-provider=keycloak)

- Keycloak must start with `--features=token-exchange,admin-fine-grained-authz`. The BC-01 adapter issues login tokens by token exchange with `requested_subject` (impersonation); without the features the exchange answers 400/403 and login fails with `IDENTITY_ACCESS_PROVIDER_UNAVAILABLE`.
- The client `JOBSITE_KEYCLOAK_CLIENT_ID` (default `jobsite-iam`, confidential, service account on) needs the impersonation permission for users. Run `infra/keycloak/setup-token-exchange.sh` once after the realm import (it enables users-management permissions and adds a client policy to the `impersonate` scope permission; safe to run twice). Local: `docker-compose.keycloak.yml` starts Keycloak with the features and the realm `infra/keycloak/realm-jobsite.json`.
- Users are created with `username = UserAccountId`. The realm (client scope or client) needs a mapper `username -> sub` (`oidc-usermodel-property-mapper`, claim `sub`, access and id token), because the kernel `CurrentUser` reads `sub` as `UserAccountId`. The imported realm has it (`sub-is-username`) on both clients.
- The session id of the token is Keycloak's `sid` claim (P3-PH5-C): the adapter reads it from the exchanged access token and BC-01 stores the `UserSession` under it. The access token must therefore contain a UUID `sid` (Keycloak 26 puts it in the access token by default). A token without a UUID `sid` makes every call answer 401 `IDENTITY_ACCESS_SESSION_EXPIRED` (the adapter logs a warning).
- Realm roles must use the kernel `Role` enum names (`ADMIN`, `VERIFICATION_OFFICER`, `CONTENT_EDITOR`, `MATCHING_POLICY_OWNER`, `JOB_SEEKER`, `EMPLOYER_OWNER`, `EMPLOYER_RECRUITER`, `PARTNER`) in `realm_access.roles`; the authoritative roles are still the `role_assignment` rows (INV-BC01-11).
- MFA claim: `amr` is mapped from a user attribute `amr` (realm mapper `amr`). Limitation: the adapter does not set that attribute after a TOTP check, so Keycloak tokens of users without the attribute carry no `amr=mfa`, and staff routes that need `mfaVerified` stay denied (MFA_REQUIRED). The local realm sets `amr=[pwd,mfa]` on the demo admin user only. Open item (follow-up of P3-PH5-C).
- Accounts created before Keycloak was switched on (for example by the stub provider) have no Keycloak user: run `python3 infra/keycloak/sync-users.py` locally to create them (password `Demo#12345`, local only).

## 3. Configuration property prefixes

Defaults are those in `application.yml` unless stated. "code" means the default lives in the `@ConfigurationProperties` or `@Value` and was not re-read key by key here.

Platform
- `jobsite.security.mode`: `oidc` (fail closed). Developer profiles set `stub`.
- `jobsite.adapters.*`: `identity-provider` keycloak, `message-sender` logging, `blob-storage` filesystem, `text-extraction` tika-tesseract, `machine-translation` stub, `content-reader` stub, `government-registry` stub (every registry check is UNAVAILABLE in Phase 1), `notification-gateway` stub (any other value fails at startup).
- `jobsite.storage.root`: document store root.
- `jobsite.messaging.*` (kernel outbox and inbox): `max-concurrent-rounds` 10, `relay-poll-interval` 200ms, `inbox-poll-interval` 200ms, `max-attempts` 10. `retention.outbox-days` 14, `retention.inbox-payload-days` 14, `retention.interval` 1h, `retention.batch-size` 1000.
- `kernel.inbox-retention-days` (30), `kernel.inbox-retention-interval` (1h), `kernel.inbox-retention-batch-size` (1000): PROCESSED inbox rows are deleted whole after 30 days.
- `spring.datasource.hikari.maximum-pool-size`: 36.

BC-01 identity-access: `jobsite.identity-access.public-base-url`, `bootstrap-admin.email|mobile`, `keycloak.base-url|realm|client-id|client-secret`. Other keys: code.

BC-02 taxonomy: no `jobsite.*` keys in `application.yml`. The multipart ceiling is `spring.servlet.multipart.max-file-size` 10MB / `max-request-size` 11MB (BC-02 CSV limit is 5 MB).

BC-03 document-language: `jobsite.document-language.public-base-url`, `signed-url.hmac-secret`. Other keys: code.

BC-04 job-seeker-profile: `jobsite.jobseeker.*` (not in `application.yml`; defaults in code): `public-profile-base-url` `http://localhost:8080`, `registration.login-url|recovery-url`, `deletion.ack-timeout` PT72H, `retry-interval` PT24H, `escalate-after` P7D, `legal-deadline` P30D, `reconcile-interval` PT15M, `retired-skill-worker-interval` PT1M.

BC-05 employer: `jobsite.employer.verification.auto-check-delay` PT5S, `auto-check-batch` 20, `reconcile-interval` PT5M, `registry-timeout` PT3S, `claim-lease` PT60S; `signed-url-ttl` PT5M; `contact-url`, `recovery-url`.

BC-06 content: `jobsite.content.public-base-url`, `cache-ttl` 60s, `cache-max-stale` 24h, `cache-max-size` 64MB, `featured-jobs.max` 20, `embed-allowed-hosts`, `cms.base-url|api-token|webhook-secret|connect-timeout 2s|read-timeout 3s`.

BC-07 job-posting: `jobsite.jobposting.zone` Asia/Hebron, `expiry.cron` `0 0 * * * *` (`-` disables) and `expiry.batch` 100, `employer-pause.delay` PT1S and `.batch` 50, `retired-code-flag.delay` PT1M and `.batch` 50.

BC-08 partner-integration: `jobsite.partner.import.stuck-after` PT30M, `worker-delay` PT10S, `max-bytes` 10485760 (keep below the multipart ceiling), `max-rows` 5000.

BC-09 cv-job-analysis: `jobsite.cv-job-analysis.low-confidence-threshold-default` 70, `renormalization.enabled|batch 50|delay PT1M`, `query.translator-timeout` PT0.2S.

BC-10 activity-tracking: `jobsite.activity.purge-cron` `0 0 2 * * *`, `partition-cron` `0 0 1 * * *` (also once at start-up), `purge-batch-size` 5000, `partitions-ahead` 2. `jobsite.retention.activity-days` (365 in code) is the default retention of non-business records; per-type overrides under `jobsite.activity.retention.<TYPE>`; signal weights under `jobsite.activity.signal-weights.<TYPE>`.

BC-11 matching: `jobsite.matching.default-visibility` PUBLIC (PUBLIC or PRIVATE), `recalculation-chunk-size` 200, `worker.enabled|poll-interval PT0.2S|lease PT2M|max-attempts 5`, `weekly-cron` `0 0 6 * * MON` (`-` disables; the developer profiles disable it), `weekly-zone` Asia/Hebron, `weekly-batch` 200.

BC-12 job-discovery: `jobsite.job-discovery.search.top-n` 200, `search.max-page-size` 50, `filter-cache.ttl` PT15M, `alerts.max-per-job` 1000, `matching.timeout` PT0.8S, `query-understanding.timeout` PT0.5S, `opensearch.init-fatal` false, `opensearch.request-timeout` PT10S, `opensearch.search-timeout` PT3S, `index-reconciler.enabled` true and `.interval` PT10M. Connection settings are under `jobsite.opensearch.*` (url, username, password, api-key, truststore.path|password).

BC-13 application-tracking: `jobsite.application-tracking.closure.enabled` true, `closure.delay` PT1S, `closure.batch` 100, `resume-link-ttl` PT5M.

BC-14 back-office: `jobsite.back-office.follow-up.enabled` true, `follow-up.retry-interval` PT5M, `follow-up.give-up-after` PT24H, `follow-up.batch` 50, `verification-sla-working-days` 5, `verification-age-check-interval` PT15M, `verification-age.enabled` true. Settings that admins change at runtime are BC-14 system settings (key must start with a module folder name), not application properties.

BC-15 notification: `jobsite.notification.max-per-user-per-day` 20, `retry.max-attempts` 5, `deletion-snapshot-max-days` 30, `default-language` AR, `channel-policy` (classpath `notification/channel-policy.yml`), `delivery.enabled|poll PT2S|batch 50|lease PT15M`, `digest.enabled|cron "0 0 5 * * *"|batch 200|max-batches 50`, `sweeper.enabled|cron "0 30 5 * * *"`, `gateway.timeout` PT10S (the delivery lease must stay longer than it), `sms.sender-id` JobSite, `unsubscribe.base-url|hmac-secret`, `sse.timeout` PT30M, `sse.max-connections-per-user` 5, `sse.heartbeat` PT25S.

## 4. Connection pool budget

Hikari `maximum-pool-size` is 36 (comment in `application.yml`, questions.md P1-REV-POOL):
- 12 connections reserved for HTTP requests (reserve = max(2, pool/3)).
- 20 connections for messaging rounds: `jobsite.messaging.max-concurrent-rounds` is pinned to 10 and a round takes at most 2 connections.
- 4 spare. HTTP and the daemon workers therefore compete for 16.

Connection holders outside the round limiter: BC-05, BC-07, BC-08, BC-11, BC-12 and BC-13 workers; BC-14 IAM follow-up retrier (one connection plus one nested send per item) and verification-age monitor (one connection), both daemon scheduler threads; BC-15 delivery worker, digest scheduler, deletion-snapshot sweeper and up to 2 SSE renderer threads (five holders). The BC-15 send handler holds its connection for the duration of the gateway call, at most `gateway.timeout`. The comment in `application.yml` gives the worst case: if BC-15 takes all five, HTTP keeps at least 11 connections. A BC-14 request holds one connection plus up to two sequential nested owner sends. Changing the pool size, `max-concurrent-rounds` or adding a scheduler thread requires redoing this budget.

## 5. Health and actuator

- Without a separate management port the app would expose actuator on 8080; in production the actuator runs on its own port (`MANAGEMENT_PORT`, default 8081) and must not be published publicly. Startup is refused outside local, docker and it when the management port is not separate (`InboxEndpointGuard`, Q-SAGA-02).
- Developer profiles (local, docker, it) serve actuator on the application port and expose `health,info,inbox,metrics,flyway`; base config exposes `health,info,inbox`.
- `/actuator/health` (aggregate), `/actuator/health/liveness`, `/actuator/health/readiness` (probes enabled).
- The `inbox` endpoint is the dead-letter tool (list and replay): ADMIN with MFA, management port only, every replay logged with the admin id (Q-SAGA-02).
- Known behaviour (P3-W6-OPS): the OpenSearch health indicator is part of the aggregate, so `/actuator/health` returns 503 while OpenSearch is down. The host still starts (the BC-12 index initializer is non-fatal and retries lazily) and liveness and readiness stay UP. The compose healthcheck of the `app` service calls `/actuator/health` and waits for 200, so a stopped OpenSearch makes the container unhealthy. Moving the healthcheck or any orchestrator probe to `/actuator/health/readiness` is a Phase 5 option, not done. Search, listing and the purge of seekers with saved searches need OpenSearch at runtime.
- Dead job-discovery rows (DEAD in the BC-12 work tables): there is no rebuild or backfill of the listing index (DEF-W6-JD-01); the runbook line for how to handle them is still open. UNVERIFIED how to repair a DEAD row by hand.

## 6. Notification gateway (guarded stub)

BC-15 ships only the guarded logging stub gateway (`jobsite.adapters.notification-gateway=stub`): no provider and no outbound network; any other value fails at startup. Mandatory notifications (six types) are still queued and recorded.

Do not wire a real SMTP or SMS adapter before the send-transaction split (P3-BC15-DEFER-SEND-TX): `SendDelivery` runs inside the bus transaction and holds a database connection for the whole gateway call. That is acceptable for the stub (timeout PT10S, one worker thread per node, no row lock held) and not for a real provider. The split is prepare (transaction), gateway call (no transaction), record (transaction), keeping `SendDelivery` as the one-shot command because locked test I03 calls it that way.

Privacy exception P05: admin and officer free-text reasons are stored in notification `params`.

## 7. Backup and retention

PostgreSQL is the system of record (volume `pgdata` in compose); OpenSearch (volume `osdata`) holds search and listing indexes. Whether the OpenSearch indexes can be fully rebuilt from PostgreSQL is not established: there is no listing rebuild or backfill (DEF-W6-JD-01), so back up OpenSearch as well. No backup tooling exists in the repository.

Retention that exists in code:
- Outbox: PUBLISHED rows deleted after 14 days (`jobsite.messaging.retention.outbox-days`), per module schema. The 14 days are pending legal and privacy confirmation (P3-OUTBOX-PII).
- Inbox: payloads of PROCESSED and REJECTED rows scrubbed after 14 days; PROCESSED rows deleted whole after 30 days (`kernel.inbox-retention-days`).
- Activity tracking: non-business records purged after 365 days by default; business records are never purged by retention. Purge-vs-anonymise of business records on seeker deletion awaits a legal check (BC10-Q09).
- Identity access: monthly access-log partitions are created ahead and old ones dropped (`AccessLogPartitionMaintainer`); the retention period is UNVERIFIED here.
- BC-14 audit log: kept forever. It holds user ids and admin free-text reasons and does not take part in account deletion; a legal check is required (P21). An `admin_follow_up` retention job does not exist.
- BC-15 notifications, delivery log and digest items: retention undecided (P3-BC15-DEFER-RETENTION); nothing is purged by age. The deletion snapshot is bounded by `deletion-snapshot-max-days` 30 and the sweeper.
- Event #38 (BC-14) is published with `reason` null; the free admin text stays only in the audit log (P3-BC14-PII).
- Named free-text exceptions to the no-free-text-in-events rule: partner job text (#35, P3-BC08-P02) and seeker search keywords (#29, P3-BC12-PII), both covered by the 14-day outbox retention.

## 8. Gate pipeline

`scripts/gate.sh <gate> [BC-NN|KERNEL]`. The only valid result is its last line `GATE <name> <PASS|FAIL> exit=<code>`. Logs are in `build/gates/`.

Gates: `build` (assemble and spotlessCheck), `unit`, `arch` (tests/architecture), `integration` (Testcontainers, needs Docker), `coverage`, `locked` (hash check of every locked test file in `build/locks/tests.lock`, no new unlocked file in a locked root, no `@Disabled` or assumed-away test), `red`, `lock`, `mutation` (PIT per module on domain and application code, or KERNEL), `all` (= build, arch, locked, unit, integration, coverage; mutation runs separately), `system` (tests/system, full host on Testcontainers, always re-run), `smoke`.

Mutation thresholds: Core modules 80 percent, Supporting and Generic modules 70 percent.

`smoke` builds the boot jar, runs `docker compose up -d --build`, polls `/actuator/health` (`HEALTH_URL`, default `http://localhost:${APP_PORT:-8080}/actuator/health`, up to about 3 minutes), runs every executable `scripts/smoke.d/*.sh` with `BASE_URL` set, then `docker compose down` (without `-v`; use `SMOKE_KEEP=1` to leave it running). Smoke set: `00-flyway` (every module schema migrated, kernel tables present), `10-taxonomy`, `20-document-language`, `30-identity-access`, `40-job-seeker-profile`, `50-employer`, `60-content`, `70-job-posting`, `80-partner-integration`, `90-cv-job-analysis`, `94-notification`, `95-activity-tracking`, `96-back-office`, `97-matching`, `98-application-tracking`, `99-job-discovery`. For a second stack use `COMPOSE_PROJECT_NAME`, `POSTGRES_PORT`, `OPENSEARCH_PORT`, `APP_PORT` and clean up with `docker compose down -v`.

## 9. Known limitations and open items

Decisions needed (see `build/reviews/wave-7.report.md`, `wave-6.report.md`, `build/questions.md`):
- P21: audit log retention and account deletion (legal).
- Employer ban, deactivate and reinstate (Phase 5, P3-PH5-B1): the owner step (BC-05) still stops the chain when it is rejected. Each member account step then runs independently of the others. A member step that is UNAVAILABLE is audited as REJECTED and stored as its own follow-up (retried every 5 minutes for 24 hours, then GAVE_UP); other rejections are audited and reported without a follow-up. Known gaps: a failed member lookup is only logged (no row to retry, so the remaining members keep their login until an admin acts); a member in PENDING_ACTIVATION is rejected by BC-01, is not retried and can still activate later; a member added after the ban is not covered. Operational exposure: with IAM down, N members mean N sequential timeouts inside one HTTP request and one DB transaction; an audit-write failure in the middle of the loop stops the remaining members and rolls back the earlier audit rows, but not the IAM calls already made.
- P3-BC15-DEFER-RETENTION and P3-BC15-DEFER-SEND-TX (sections 6 and 7).
- P3-W6-OPS: health 503 while OpenSearch is down (section 5).
- Outbox and inbox 14-day retention pending legal confirmation; BC10-Q09 purge vs anonymise.

Deferred technical items: P3-BC07-DEFER (countPublished SQL grouping, flag-worker poison tasks, reference-list cache), P3-BC07-S3 (stored admin remove reason is free text), P3-BC08-FENCE (a partner import run longer than `stuck-after` can corrupt counts, no claim token; publishing stays idempotent), P3-W3-GOV (BC-08 does not validate governorate codes, rejection by BC-07 is not shown to the partner), P3-BC09-DEFER (events for a seeker in DELETION_REQUESTED end REJECTED with SEEKER_NOT_FOUND; the CV text extraction holds a seeker advisory lock and a connection for up to 60 s), P3-BC11-DEFER (candidate-search pre-filter, scheduler catch-up, shortlist removed_at), P3-BC12-DEFER (no listing rebuild, OpenSearch response-size cap and stale-connection retry), P3-BC13-DEFER (closure worker per-item claim, narrow apply and closure race), P3-GW1-CR-S2 (concurrent wrong TOTP codes: about N guesses per lock window, same pattern in login MFA), P3-GATE-REDMAXERRS (`gate.sh red` caps javac errors at 100), BC-10 kernel follow-ups.

BC-14 open nits: audit trigger is row-level only (TRUNCATE not blocked), no `admin_follow_up` retention job, the #18 handler holds an inbox connection while waiting for the advisory lock.

Phase 5 backlog: SYSTEM lock root for `tests/system` in `gate.sh`. Done in Phase 5: the BC-01 `IdentityProvider` is split; the staff-only admin methods are in `IdentityAdministration` (R26).

Government registry (BC-05) is a stub: every check is UNAVAILABLE. Machine translation is a stub. No real notification provider exists.
- Keycloak adapter: `amr` (MFA) is not set on issued tokens, see section 2a.
