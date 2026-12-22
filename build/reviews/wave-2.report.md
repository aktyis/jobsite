# Wave 2 gate report (G-W2): 2026-12-22

Wave 2 consists of three modules: BC-04 job-seeker-profile, BC-05 employer and BC-06 content.
- All three are DONE (Phase 3 step 3.9).
- Wave integration (Phase 4) is complete: system tests, stand-in swap, deploy and smoke.

This report asks the human to decide the open items below and to approve wave 3: BC-07 Job Posting & Management and BC-08 Partner Integration.

## Gates (verified by the orchestrator in a clean worktree of 99af0b5)

| Gate | Result |
|---|---|
| `gate.sh all`, the whole build (build, arch, locked, unit, integration, coverage) | PASS |
| `gate.sh system` (new in this wave; `tests/system`, always re-run) | PASS, 20 tests |
| `gate.sh smoke` against the `docker compose` stack (POSTGRES_PORT=55432) | PASS: health, Flyway for all 6 schemas, one happy path per module (BC-01..BC-06) |
| `gate.sh mutation` | BC-04 969/1011 (95.8%), BC-05 670/698 (96%), BC-06 460/480 (95.8%); threshold 70% |

## Tests

| Suite | BC-04 job-seeker-profile | BC-05 employer | BC-06 content |
|---|---|---|---|
| Acceptance (locked) | 140 | 110 | 103 |
| Integration (locked) | 32 | 48 | 52 |
| Builder unit tests | 124 | 126 | 159 |
| Mutation (PIT) | 969/1011 (95.8%) | 670/698 (96%) | 460/480 (95.8%) |
| Test audit | APPROVE (loop 2) | APPROVE (loop 2) | APPROVE (loop 2) |
| Code review | APPROVE, 1 SHOULD fix loop | APPROVE (loop 2) | APPROVE (loop 2) |
| Arch review | APPROVE | APPROVE | APPROVE (loop 2) |
| Mutation audit | APPROVE (loop 2; loop 1 found 99 GAPs, all closed with unit tests) | APPROVE (loop 2) | APPROVE (loop 2) |

Shared suites:
- architecture: 165;
- kernel: 261 unit and 60 integration, plus 122 building-blocks unit tests;
- system: 20 (up from 10 in wave 1).

Wave 1 modules all re-pass. One test is skipped locally: BC-03's OCR test, because Tesseract is not installed here (P3-ENV-01).

## Phase 4 (wave integration)

**System tests** (`tests/system`, 20) run through the real outbox relay and inbox:
- AccountDeletion end to end across real BC-01, BC-03 and BC-04:
  - happy path;
  - ack before the process exists;
  - rejected purge, then a 72 h stall and re-publish;
  - DEAD inbox row, then 7-day escalation in the admin list, replay via `/actuator/inbox`, and completion.
- Employer activation and EmployerVerification steps 1–4.
- Taxonomy retirement #36 flags the retired skill in BC-04.
- The #39 security setting reaching BC-01.
- One REST happy path per module.

BC-05 has no part in AccountDeletion: no subscriber to #8.

**Stand-ins:**
- The BC-04 stand-in is removed; BC-05 and BC-06 never had one.
- Still stood in: BC-14 back-office (#39), and the purgers of unbuilt BC-09 to BC-13 in AccountDeletion.

**Deferred** (participants not built):
- EmployerVerification steps 5–11 (BC-14 officer step, the REQUIRES_NEW case, BC-12, BC-15);
- notifications on #8, #53 and #43;
- sagas 3–7.

**Deploy:** `docker compose` stack (app :8080, PostgreSQL :55432, OpenSearch). BC-06 runs with its stub CMS reader, not Strapi (see decision 1).

## Notable events during the wave

**Defects found by integration and fixed:**
- **Kernel, nested query (P4-W2-NESTED-QUERY).** In the real host, a query asked inside a handler failed: the host's JPA transaction manager cannot make savepoints.
  - Effect: the BC-04 CV upload returned 500, and BC-05 upload and signed URLs were also affected.
  - Fix: the bus now manages a JDBC savepoint itself, and it works under both transaction managers (`NestedQueryTransactionManagersIT`).
  - Module tests missed it because they stub the document store.
  - The new `system` gate makes sure this kind of failure can't pass all gates again.
- **Kernel, unrouted-event throttle (P3-KERNEL-UNROUTED-TICKER).** The throttle used the business clock, which blocked events under frozen test clocks. It now uses a monotonic ticker.

**Human unlocks of locked tests** (test-only, no assertion weakened):
- P3-BC04-LOCK-DUP: a duplicate test method name.
- P3-BC05-LOCK-NULL: helpers that read nullable columns with `singleValue()`.

**Issues found in review and fixed:**
- BC-05: a re-verified employer could get stuck PENDING (B1).
- BC-04:
  - the reconciler now pages by key and has a backstop;
  - escalation signals fire only after commit;
  - the timeout order is checked at startup;
  - retired-skill tasks back off and give up after 10 tries.

**BC-04 mutation loop 1** closed 99 GAPs, mostly missing save assertions and the no-resurrection guards on deleted seekers. The cause was acceptance fakes that hold objects by reference.

**Process lesson (P3-BC04-LOCK-DUP):** compile red tests against a throwaway stub before locking.

## Decisions for the human

| # | ID | Question | Orchestrator recommendation |
|---|---|---|---|
| 1 | P3-KERNEL-NONTX-QUERY | The query bus always opens a DB transaction, so BC-06's Strapi adapter holds a pooled connection for the whole HTTP call, and guests control the cache keys. Add an opt-in kernel query path that runs without a transaction? | **Yes.** A kernel change at the start of wave 3. Until then BC-06 stays on the stub reader in shared environments. |
| 2 | P3-OUTBOX-PII | Published outbox rows are kept forever, so personal values in payloads (#9 deletion reason, #6 salary) outlive the INV-15 purge. Options: (a) a retention job deleting PUBLISHED rows after N days; (b) scrubbing a purged subject's payloads; (c) keeping such fields out of payloads. | **(a) + (c).** A kernel retention job (e.g. N = 14 days, which needs a legal/privacy OK) and, from wave 3 on, no free-text PII in event payloads. |
| 3 | P3-GW1-CR-S2 | N concurrent wrong TOTP codes are all checked before any is counted, giving about N guesses per lock window. Every failure still counts and the lock still triggers. The login MFA check has the same pattern. | **Phase 5 hardening**, together with rate limiting (per-account serialization of TOTP attempts). Not blocking. |
| 4 | P3-BC05-ARCH-ROLE | Add an ArchUnit rule that officer/admin application handlers require the officer/admin permission? Today code and review enforce it. This changes the locked architecture suite. | **Yes.** The architect writes it, and the human approves the lock. |
| 5 | P3-BC05-CR-B1 | Add a locked acceptance case "reverify → approve/reject" for BC-05? Builder unit tests already cover the fix. | **Yes.** Small, and it pins a real bug. |
| 6 | G-W2 | Approve wave 3 (BC-07 Job Posting & Management, BC-08 Partner Integration). | **Approve.** |

## Carried to later phases (no decision needed now)

**Phase 4 / CI:**
- P3-BC01-KC and G-W1 CR-S1: Keycloak realm, TOTP replay guard.
- P3-BC01-S8: pool sizing.
- P3-BC01-R5: now possible, since BC-05 is built.
- Strapi `infra/cms` (P3-BC06-CR-STUB).
- OCR tests unskipped in CI (P3-ENV-01).

**Phase 5:**
- P3-BC03-S4 (encryption at rest);
- P3-BC03-B1;
- P3-BC06-CR-R1 (cache-load `Error` waiters);
- P3-BC04-MUT-LINKS: `"links":[null]` must map to 400, not 500;
- BC-04 infrastructure adapter error mapping (BC-01/BC-03 → BC-04) has no unit tests;
- decision 3 above.

**Next Vault sync (package errata):**
- Foundations §9.1 and Saga Catalog naming;
- BC-06 T-PAGE, T-REF, CR-LANG;
- BC-05 T-REASON, App. C item 5 and LIMITS;
- the BC-04 JDBC-vs-JPA wording (P3-JDBC).

**Frontend notes:** P3-BC06-CR-N8. Only CMS `body` fields are HTML; everything else renders as plain text.

## Environment notes

- Usage limits paused agents several times. Agent worktrees were cleaned while paused, so persistent work now runs in manual worktrees under `.claude/worktrees/`.
- Port 5432 is taken on this machine. Export `POSTGRES_PORT=55432` for `docker compose` as well as for `gate.sh smoke`. One smoke run was voided because compose failed and the check hit a leftover stack.
- Docker Desktop stops from time to time; integration, system and smoke gates need it running.
