# Wave 7 report: BC-14 Back-office (Supporting), BC-15 Notification (Generic)

Date: 2026-12-23. Status: integrated, awaiting human gate G-W7. All 15 modules are built and integrated.

## Modules
- BC-14 Back-office: 9 slices (S0-S8), 31 ACs, 145 acceptance invocations + 56 integration invocations (locked, 60 files), U01-U12 plus CSV, upstream-adapter and write-failure unit tests. Mutation 476/530 = 89% (Supporting gate 70%). Reviews: code CHANGES_REQUESTED (1 BLOCKING CSV formula injection, fixed) and architect APPROVED (seven staff-only contracts marked @StaffOnly, annotation only).
- BC-15 Notification: 9 slices (S0-S8), 25 ACs, 92 acceptance + 42 integration methods (locked, 46 files), U01-U20 plus adapter, gateway, token and scheduler tests. Mutation 710/796 = 89% (Generic gate 70%). Reviews: code APPROVE WITH CONDITIONS (7 SHOULD), architect APPROVE after 2 BLOCKING (Foundations 6.2 rows; purge dropped the mandatory request-received mail on a republished #8), all fixed.
- Orchestrator-verified in worktrees: locked (905 files), arch (168), gate all, integration --rerun-tasks, mutation, system tests in a clean worktree.

## Integration
- BC-14: host @Import, jobsite.back-office.* keys, stand-in removed (UpstreamStandIns BACK_OFFICE, PARTNER_ONBOARDED_HANDLER, PublishAsBackOffice, V1__system_test_bc14_stand_in.sql), T-SYS-20 now uses the real settings PUT. Human unlock P3-W7a-UNLOCK. System tests 44 -> 51 (T-SYS-93..99). Smoke 96-back-office.sh.
- BC-15: host @Import, jobsite.notification.* keys, guarded stub gateway only (no real provider, no outbound network), HMAC secret from env only. BC-15 has no stand-in and is not an account-deletion saga participant (saga still ends with exactly 7 acks). Hikari pool 30 -> 36 with jobsite.messaging.max-concurrent-rounds pinned at 10 (12 for HTTP, 20 for rounds). System tests 51 -> 62 (T-SYS-100..110). Smoke 94-notification.sh; full smoke set of 16 scripts passed on a separate compose project.
- System-test audit (build/reviews/wave-7.system-tests.md): first round REQUEST_CHANGES (B1 real BC-15 race, B2 vacuous status range); both fixed, delta audit APPROVE (be4880e): B1 fixed in every ordering with no deadlock risk, sweeper intact, no assertion weakened, BC-14 statuses checked against the packages. Open optional items: S-D1 add error codes next to the BC-14 status assertions, N-D1 add EMPLOYER_NOT_FOUND to the BC-05 ban/deactivate error row at the next Vault sync, N-D2 T-SYS-97 restore can fail silently when the test body already failed, N-D3 staleOptOut writes two preference tables by SQL. The four new B1 unit tests are mock-based; the real race is covered by T-SYS-109 (5 green reruns).

## Defects found by end-to-end runs and reviews
- BC-15 snapshot erase race: final mail delivered, snapshot erased while the request-received mail was still PENDING, mail SKIPPED NO_CONTACT (mandatory mail lost). Found by the system-test audit (flaky T-SYS-109). Fixed in production (DeletionSnapshots.eraseWhenNoMailNeedsIt, per-seeker advisory lock), 4 interleaving unit tests, system test stable over 5 reruns.
- BC-15 purge on a republished #8 skipped the pending request mail (architect B2), fixed earlier.
- BC-14 locked-test defect ScriptedOwners.java:61 (List.of on a null argument): human unlock P3-BC14-UNLOCK, one line.

## Human decisions in this wave
- P3-BC15-DEFAULTS, P3-BC14-DEFAULTS (defaults accepted; BC-15 mandatory set = six types per G0 BC15-Q12); P3-BC14-PII (#38 published with reason = null, free admin text only in the audit log); unlocks P3-BC14-UNLOCK, P3-W7a-UNLOCK.

## Errata applied (Foundations + Vault)
- Foundations 6.2: one BC-14 row (all audit entries of one admin action plus at most one ModerationCase or SystemSetting; read models not counted) and six BC-15 rows (dispatch of one source event, seeker deletion on #8, completion on #53, snapshot erase, digest send, mark all read). BC-15 package erratum for the six mandatory types.

## Attention items for G-W7
- P05: officer/admin free-text reasons are stored in notification `params` (named privacy exception).
- P07: tombstone guard: events for a deleted seeker after #8 create nothing; delivery log anonymised after erase.
- P12: six Foundations 6.2 rows for BC-15 (plan said four), applied.
- P21: the BC-14 audit log keeps seeker/user UUIDs and admin reasons forever; no account-deletion participation. Legal check needed (see build/reviews/BC-14.arch.md).
- P3-BC15-DEFER-SEND-TX: SendDelivery holds a DB connection during the gateway call; acceptable only for the guarded stub gateway; must be split before any real SMTP/SMS adapter.
- P3-BC14-DEFER-MEMBERS: employer ban/deactivate stops the member loop at the first rejected member (as the package says), the rest keep their login and a second ban is rejected by BC-05; a failing member lookup is only logged. Product decision needed.
- P3-BC15-DEFER-RETENTION: retention periods for delivery log, notifications and digest items.
- P3-W6-OPS: OpenSearch down makes /actuator/health 503.
- Cosmetic: T-SYS-70 DisplayName and HostBootSystemTest display text are stale; an optional clean `notificationGatewayDelegate` bean in SystemTestConfiguration would replace the reflection seam in NotificationFixtures (needs an unlock).

## Phase 5 backlog
- Add a SYSTEM lock root for tests/system in scripts/gate.sh (stand-ins are now gone).
- Split BC-01 IdentityProvider into a staff-only IdentityAdministration interface (text in build/reviews/BC-14.arch.md).
- Remove unused opensearch-java and httpclient5 from gradle/libs.versions.toml.
- Carried deferrals: P3-BC07-DEFER, P3-BC07-S3, P3-BC08-FENCE, P3-W3-GOV, P3-BC09-DEFER, P3-BC11-DEFER, P3-BC12-DEFER (DEF-W6-JD-01), P3-BC13-DEFER, BC-10 kernel follow-ups, BC10-Q09 (legal), P3-GW1-CR-S2, P3-GATE-REDMAXERRS.
- BC-14 NITs left open: schema-qualified SQL in migrations, row-level-only audit trigger (TRUNCATE not blocked), Dtos in api not api.dto, admin_follow_up retention job, #18 handler holds an inbox connection while waiting for the advisory lock.
- Docker Desktop was started by an integration engineer in wave 5 and is still running.
