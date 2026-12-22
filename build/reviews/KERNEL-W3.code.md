# KERNEL-W3 code review (fresh context)

Scope: `git diff 81bfd7e..87bbec4` on `build/kernel-w3` (shared kernel: non-transactional query path, MessageRetentionJob, kernel migration V0_2 + two-pass ModuleFlywayMigrator, host application.yml).
Decisions in scope: questions.md P3-KERNEL-NONTX-QUERY, P3-OUTBOX-PII (G-W2), P4-W2-NESTED-QUERY.

Method note: the reviewer had no shell, so `git diff` was not run. The files the brief names were read at branch head in the worktree `.claude/worktrees/kernel-w3`. The reviewer ran no gate and claims no gate result.

Paths below are relative to `src/building-blocks/infrastructure/src/main/java/org/jobsite/buildingblocks/infrastructure/` (`infra/`) unless they are written out in full.

## Summary of what was checked and found sound

- **Two-pass migrator, ordering.**
  - Pass 1 uses `outOfOrder(true)` with the target `0.2147483647?`, so it can only apply `V0_n`.
  - Every module version is `>= 1` (R22), so pass 1 can never apply a module migration out of order, and it never applies a pending module migration at all.
  - Pass 2 runs with the defaults (in order, validated), so a module migration placed below an applied one is still refused.
  - On a fresh schema the order stays `V0_1, V0_2, V1…`. On an existing schema `V0_2` is recorded after `Vn` with state OUT_OF_ORDER. A rerun is a no-op (`KernelMigrationLaneIT`).
  - Checksums are per schema and unchanged. Flyway's advisory lock covers each pass, so concurrent instance startups stay safe.
  - No module has `R__`, callbacks or Java migrations, which would have run in pass 1 as well.
  - No module migration touches `outbox` or `inbox`.
- **Retention SQL.**
  - Both statements filter on status inside the locking CTE and check it again in the outer `DELETE`/`UPDATE`. PENDING outbox rows and RECEIVED/FAILED/DEAD inbox rows cannot match.
  - `MATERIALIZED` plus `FOR UPDATE SKIP LOCKED` bounds each batch to `:limit` and lets several instances work on disjoint rows.
  - Both partial indexes match the query predicates literally, so the planner can prove them.
  - Timestamps are bound through `Rows.utc` as `TIMESTAMP_WITH_TIMEZONE`. The cutoff comes from the business `Clock`, the same clock that writes `published_at` and `processed_at`. The cutoff is exclusive and tested.
  - A row whose relay lease is held is PENDING, so it is out of scope. `markFailed` on a row that was already deleted updates 0 rows.
- **Non-transactional path.**
  - `ForeignTransactions.reject` still runs before the opt-in branch. A nested ask inside a transaction still goes through the K-47 savepoint for both the JDBC and the JPA manager (`NonTransactionalQueryIT`, parameterised).
  - The QUERY frame is pushed, so `MessageContext` and K-42 hold.
  - The command bus still rejects a send from a QUERY frame.
  - Because the `OutboxEventPublisher` check order was swapped, a QUERY frame now gets the K-42 message whether or not a transaction is active. No existing path changes outcome.
  - `open-in-view: false` (application.yml:14) means no request-scoped EntityManager pins a connection. JdbcClient outside a transaction releases its connection after each statement.

## BLOCKING

None.

## SHOULD

**S1. Rolling back the app (or running mixed versions) breaks once V0_2 is applied.** `ModuleFlywayMigrator.java:72-75`, `src/main/resources/db/kernel/V0_2__message_retention.sql`
- After V0_2 runs on an existing schema, the history holds `0.2` below the highest applied module version.
- A binary built before this change does not resolve `0.2`. Flyway therefore classifies it as MISSING, not FUTURE. The default `ignoreMigrationPatterns="*:future"` does not cover MISSING, so validation fails and that instance will not start. This applies to an app rollback and to an old instance restarting during a rolling deploy.
- Module migrations do not have this problem: a new `V6` is above the old binary's highest version, so it counts as FUTURE and is ignored.
- Each future `V0_n` will cause the same hazard.
- Fix: one of the following.
  - Accept MISSING kernel versions explicitly. Flyway cannot scope a pattern to a version, so this means `ignoreMigrationPatterns("*:future", "*:missing")` in pass 2 only, together with a check that the missing versions are all `0.x`.
  - At minimum, record in questions.md and the deploy runbook that a release containing a new `V0_n` cannot be rolled back without a manual history edit.

**S2. PII remains in the `last_error` of REJECTED rows indefinitely.** `infra/messaging/JdbcInboxStore.java:182-187` (written), `:283-293` (scrub does not touch it)
- `markRejected` stores `error.code() + ": " + error.message()`. Domain messages can carry user values.
- REJECTED rows are never deleted (`InboxRetentionJob` only deletes PROCESSED). The scrub at `:290` resets only `payload`.
- So the free text that P3-OUTBOX-PII aims to remove survives the INV-15 purge in every REJECTED row.
- Fix: in the same UPDATE, set `last_error` to the error code only (store the code separately or cut at the first `": "`), or to NULL. Add an assertion to `MessageRetentionIT.inboxScrub`; the fixture currently does not set `last_error` on inbox rows at all.

**S3. Some PII is out of retention scope by design, and the decision record does not say so.** `application/.../InboxPayloadRetention.java:19-20`, `infra/messaging/JdbcOutboxStore.java:163-172`
- DEAD inbox rows keep the payload and `last_error` forever, because replay needs them. `last_error` comes from `Rows.describe(e)`; for deserialisation errors it can include Jackson's source excerpt of the payload.
- An outbox row that keeps failing stays PENDING with its payload forever.
- Both are reasonable defaults, but neither is listed in questions.md. Add a P3-OUTBOX-PII follow-up stating the following, so legal/privacy sees it together with "confirm N":
  - DEAD and PENDING payloads are retained until replay or manual discard;
  - an INV-15 purge does not reach them.

**S4. Foundations now contradicts the code, so errata are needed.** `build/design/packages/00-Shared-Foundations.md`
- :776 (§6.2 item 6, G-XQ-16) and :1139 (FND-Q06) still say "PUBLISHED rows of business events are kept permanently … the event history that EM §1 Phase 2 readiness and EM §7.7 require".
- :640 (K-42) still says every `ask` runs in a read-only transaction.
- :701 still describes nested asks as `PROPAGATION_SUPPORTS`, which was already stale after P4-W2.
- Record the errata (questions.md + next Vault sync).
- Have the architect confirm that no later BC (Phase 2 broker readiness, EM §7.7 consumers, BC-12 analytics backfill) planned to replay from outbox history. Once rows are deleted, that history is gone.
- The rationale in `OutboxRetention.java:14-15` ("every subscriber inbox already holds its own copy") is also wrong for two cases:
  - rows marked PUBLISHED by `publishUnrouted`, which went to no inbox;
  - PROCESSED inbox rows, which are deleted at 30 days.

**S5. K-42 "a query never commits anything" is no longer enforced for opted-in handlers.** `infra/messaging/TransactionalQueryBus.java:112-114`, `application/.../NonTransactionalQueryHandler.java:20-24`
- Before this change, a JDBC write in a query handler at top level was always rolled back. In a `NonTransactionalQueryHandler` it now auto-commits, and a Spring Data `save` commits in its own transaction.
- The Javadoc says "must only read", but only code review enforces it.
- The tests show the problem without guarding against it:
  - `NonTransactionalQueryIT.RemoteWrite` (`:176-181`) checks only the nested case, where the write is rolled back;
  - nothing checks or forbids a write at top level.
- Fix (cheapest option first):
  - an ArchUnit rule that `NonTransactionalQueryHandler` implementations do not depend on a module's write repositories or ports;
  - or a builder-brief and review checklist item, recorded in questions.md.
- Also note in the Javadoc that JPA lazy loading outside the handler's repository calls fails (no persistence context spans the handler).

**S6. The migrator's main safety claim is not tested.** `src/building-blocks/infrastructure/src/test/java/org/jobsite/buildingblocks/infrastructure/KernelMigrationLaneIT.java:74-104`
- The test covers a fresh schema, a backfilled V0_2 and a rerun.
- It does not show that a module migration is never applied out of order. Missing case: with `V0_1, V1, V3` applied, add `V2` and expect the migrator to throw, with `V2` still unapplied after pass 1.
- It also does not show that pass 1 applies no module migration: with `V0_1, V0_2` applied and module `V1` pending, assert that after pass 1 only the kernel lane changed. This needs pass 1 to be reachable, for example a package-private `migrateKernelLane(schema)`.
- The invariant "kernel migrations only touch outbox/inbox" (`ModuleFlywayMigrator.java:29-30`) is only documented. If a future `V0_3` read a module table, it would fail on a fresh database, because pass 1 runs before any module migration.
- Add a cheap guard: a unit test that scans `db/kernel/*.sql` and fails if it finds a table name other than `outbox`/`inbox`. Also add a sentence to R22 / §7.4.

## NIT

- **N1. `V0_2__message_retention.sql:7,13`, `:11`.**
  - `CREATE INDEX` is not `CONCURRENTLY`. It takes a SHARE lock and blocks every outbox/inbox insert, so command transactions in still-running instances stall for the whole build. The outbox may be large, since PUBLISHED rows have never been deleted.
  - `ADD COLUMN` needs an ACCESS EXCLUSIVE lock and can queue behind long transactions.
  - This is acceptable before production. Before the first production deploy that carries a kernel migration, either use `CONCURRENTLY` (with Flyway `executeInTransaction=false` for that script) or note the deploy window in the runbook.
- **N2. `infra/messaging/MessageRetentionJob.java:165`.**
  - With SKIP LOCKED, a short batch can mean "another instance holds rows", not "done". The run then stops early and leaves expired rows until the next interval. This is harmless, but the class Javadoc (`:35-38`) implies full coverage.
  - The same pattern makes `MessageRetentionIT.concurrentInstances` (`:148-163`) theoretically timing-dependent. Both instances stop early only in a rare interleaving.
- **N3. `MessageRetentionJob.java:189-190`.** The first run happens one full interval (1h) after start. Instances that restart more often than hourly (CI, autoscaling, frequent deploys) never run retention. `InboxRetentionJob` has the same issue. Consider a short initial delay.
- **N4. `infra/messaging/MessageRetentionProperties.java:35-54`.** Nothing checks that `inbox-payload-days <= kernel.inbox-retention-days`. If it is larger, the scrub never runs for PROCESSED rows and runs only for REJECTED rows. A startup warning would do.
- **N5. `infra/messaging/JdbcInboxStore.java:256-264` (pre-existing).** `deleteProcessedBefore` still uses `ctid IN (SELECT … LIMIT)`. That is the rescan risk the new code's comment at `:282` describes. Also, a concurrent scrub UPDATE moves the tuple's ctid, so the DELETE silently skips that row for this run. Port it to the same `MATERIALIZED` CTE.
- **N6. `src/building-blocks/infrastructure/src/test/java/org/jobsite/buildingblocks/infrastructure/messaging/NonTransactionalQueryIT.java:211`.**
  - `activeConnections` is sampled before the handler's own SELECT, so it proves that nothing is held on entry. It does not prove that nothing is held during a remote call that follows a DB read, which is the realistic BC-06 shape (read, then HTTP).
  - Sample again after the read. For the JPA case, also read through a shared `EntityManager` rather than JdbcClient.
- **N7. `MessageRetentionIT`.**
  - No case checks that a PUBLISHED row locked by another transaction is skipped and not waited on. Hold `SELECT … FOR UPDATE` in a second connection, run the job, and assert it returns without deleting that row.
  - No case covers the interaction with `InboxRetentionJob`: a scrubbed PROCESSED row older than 30 days is still deleted.
- **N8. Unenforced R22 rule.** A module migration named `V0_x` by mistake would now be applied silently, out of order, in pass 1. An ArchUnit/resource test enforcing "module migration versions >= 1" (R22) would close this. It could share the scan with S6.

## Verdict

APPROVE. There is no BLOCKING finding. S1–S6 should be fixed or recorded in questions.md before the first shared-environment deploy of this kernel change; S1 and S2 before any production use.
