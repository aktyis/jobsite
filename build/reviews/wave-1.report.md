# Wave 1 gate report (G-W1) — 2026-12-08

Wave 1 = BC-01 identity-access, BC-02 taxonomy, BC-03 document-language. All three modules are DONE (Phase 3 step 3.9) and wave integration (Phase 4) is complete. This report asks the human to approve wave 2.

## Gates (verified by the orchestrator in a clean worktree of HEAD)

| Gate | Result |
|---|---|
| `gate.sh all` (whole build: build, arch, locked, unit, integration, coverage) | PASS |
| `:tests-system:test` (wave-1 system tests) | PASS, 10 tests |
| `gate.sh smoke` against the `docker compose` stack | PASS (health, Flyway, one happy path per module) |
| `gate.sh mutation` BC-01 / BC-02 / BC-03 | PASS, 84% / 89% / 85% (threshold 70%) |

## Tests

| Suite | BC-01 identity-access | BC-02 taxonomy | BC-03 document-language |
|---|---|---|---|
| Acceptance (locked) | 133 | 127 | 56 |
| Integration (locked) | 51 | 120 | 28 (1 skipped locally: OCR, no Tesseract; must run in CI, P3-ENV-01) |
| Builder unit tests | 96 | 83 | 74 |
| Mutation (PIT, domain + application) | 848/1004 (84%) | 913/1022 (89%) | 208/244 (85%) |
| Reviews | code APPROVE (2 fix loops), arch APPROVE (1 fix loop) | code APPROVE, arch APPROVE (1 fix loop) | code APPROVE, arch APPROVE (1 fix loop) |

Shared: kernel 321, architecture 165, system 10. Escalations: none.

## Phase 4 (wave integration)

- Host imports all three modules; no stubs were needed.
- System tests (`tests/system`): host boot (one context, one datasource, three schemas, health UP); AccountDeletion #8 fan-out through the real outbox relay and inbox to BC-03 (purge + #46 ack) and BC-01 (PURGE_PENDING, purge after 60 min, #46 ack once; duplicate #8 has one effect); #39 security setting reaches BC-01 and changes lockout; one REST path per module. BC-04/BC-14 are stood in by test-only publishers that make host startup fail once the real modules join, so they cannot be forgotten.
- Deploy: `docker compose` stack (app :8080, PostgreSQL :55432, OpenSearch); Flyway identity_access v5, taxonomy v6, document_language v1.

## Notable events during the wave

- Human unlocks of locked tests, each a test-only fix with no assertion weakened: P3-BC01-LOCK-ARCH (seam packages vs arch rules), P3-BC01-LOCK-SQL (untyped SQL parameter), P3-BC01-LOCK-ANALYZE (index-plan assertion needed fresh statistics).
- Human decisions: P3-BC01-B1 (Foundations §6.2 named exception for BC-01, copied to Vault).
- Security fixes found in review and fixed: OTP attempt race (reset-code brute force), lockout bypass under parallel requests, lock acting as a password oracle (incl. pending/disabled accounts), access-log retention missing, unbounded OCR in a DB transaction, purge leaving file names of deleted documents.
- Tooling fixes: coverage gate no longer runs the opt-in keycloakTest; `gate.sh lock/locked` skip gitignored IDE output (`bin/`, `build/`, `out/`).

## Decisions for the human

| ID | Question | Orchestrator recommendation |
|---|---|---|
| P3-BC02-S1 | Reject rename / synonym change / reorder of RETIRED taxonomy items? Needs new code `TAXONOMY_ITEM_ALREADY_RETIRED` in package §10/§12. | Yes (small, prevents edits to dead items) |
| P3-BC02-MUT-D2 | On a reference-item retire, `replacedBy` is accepted and ignored. Reject it instead? | Keep ignoring (documented), no new code |
| P3-BC01-S5 | Require proof with the current TOTP code before MFA re-enrollment? Changes the API (package §12). | Yes, in a BC-01 follow-up before release |
| T-BC01-I08 / I11 | Unlock two locked BC-01 tests to strengthen them (I08: assert the COMMON_MFA_REQUIRED denial row; I11: MFA secret for the Keycloak variant). | Yes |
| G-W1 | Approve wave 2 (BC-04 job-seeker-profile, BC-05 employer, BC-06 content). | Approve |

## Carried to later phases (no decision needed now)

- Phase 4/CI: P3-BC01-KC (Keycloak realm: user-profile attributes, token exchange; S7a/c), P3-BC01-S8 (pool sizing), P3-BC01-R5 (needs a BC-05 contract code), BC-02 R1 (log integrity violations), OCR tests must run unskipped in CI.
- Phase 5: P3-BC03-S4 (filesystem encryption at rest), extraction outside the bus transaction (P3-BC03-B1).
- Next Vault sync (package errata): BC-03 §14.1 purge wording, BC-03 §10 ExtractText STORAGE_UNAVAILABLE, BC-02 §10 publish errors, BC-01 §10 PROVIDER_UNAVAILABLE, Foundations §9.1 + Saga Catalog naming (P3-BC01-DEV).
- Arabic COMMON_* messages need native-speaker review.

## Environment notes

- Docker Desktop stopped twice during the wave; integration tests need it running.
- IDE-generated `bin/` folders in the main tree make the arch gate fail there (R22 sees SQL copies); gates were run in clean worktrees. Deleting them, or disabling the IDE's automatic Java build, is the human's call.
