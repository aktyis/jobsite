---
title: "Build Orchestrator — JobSite modular monolith (Java / Spring Boot)"
type: build-orchestrator
created: 2026-11-26
derived_from: "../BUILD_ORCHESTRATOR.md (original, kept unchanged)"
pipeline_root: "/Users/istyakrana/agentic-workshop"
project_root: "jobsite"
stack: "Java 21 + Spring Boot 3.x, Gradle (Kotlin DSL), PostgreSQL (schema per module), in-process outbox (decided 2026-11-28)"
inputs:
  - Vault/Design/Tactical-Design-Phase1.md
  - Vault/Design/DDD-Domain-Analysis.md
  - Vault/Stories/ (Event-Map-Phase1.md, Bounded-Contexts-Phase1.csv, Bounded-Context-Map-Phase1.drawio, User-Stories-Phase1.md, user-stories/US-*.md)
  - Vault/Handover_Packages/ (00-Shared-Foundations.md + BC-01 … BC-15, produced in Phase 0b)
agents: ../.claude/agents/   (pipeline root)
state: build/
---

> **Where things live.** This copy of the playbook sits in `PROJECT_ROOT` =
> `/Users/istyakrana/agentic-workshop/jobsite`. The agent definitions stay at
> the pipeline root in `/Users/istyakrana/agentic-workshop/.claude/agents/`,
> so **run Claude Code from `/Users/istyakrana/agentic-workshop`** to pick them
> up. **Every relative path in this file (`Vault/`, `build/`, `src/`,
> `tests/`, `scripts/`, `docker-compose.yml`, `HANDOVER.md`) is relative to
> `PROJECT_ROOT`.** Every brief passes `PROJECT_ROOT`. The original playbook
> (`../BUILD_ORCHESTRATOR.md`, written for a 12-BC .NET-style project on
> `D:\`) is kept unchanged for reference.

# Build Orchestrator — JobSite

This file is the playbook for the **main Claude Code session**. When told
"run the build", the main session follows it step by step. The main session is
the **orchestrator**: it plans, dispatches subagents, reads their reports and
the gate results, updates the build state, and asks the human for decisions.
**It never writes production code or tests itself.**

The inputs are the design and stories in `Vault/` and the 16 handover packages
in `Vault/Handover_Packages/` (one shared foundations file plus one per module).
**The packages do not exist yet**; Phase 0b produces them from the Tactical
Design. The output is a running **Java / Spring Boot modular monolith with 15
modules**, deployed locally with Docker Compose. Every acceptance criterion in
each package's §14.2 is covered by a test that passes.

### What changed from the original playbook

| Area | Original | This copy |
|---|---|---|
| Modules | 12 (BC-01 IAM … BC-12 Content) | **15**, from `Vault/Design/Tactical-Design-Phase1.md` (§7 below) |
| Stack | blank, .NET-style layer names | **Java + Spring Boot**; Maven/Gradle multi-module; layer folders in lower case |
| Handover packages | handed over | **missing → new Phase 0b** derives them, human approves |
| Input names | `Context_Map.md`, `Event_Catalog.md`, `BC_Mapping.md`, `Stories_Index.md` | `Bounded-Context-Map-Phase1.drawio`, `Event-Map-Phase1.md`, `Bounded-Contexts-Phase1.csv`, `user-stories/README.md` (`Vault/README.md`) |
| Locked tests | per module under `tests/` | `tests/modules/<module>/{acceptance,integration}`; builder unit tests stay inside the module (`src/test/java`) so locking is a folder rule |
| Sagas | 7 from the old event map | 7, re-derived from Tactical Design §16 + Event Map §4 (§5 Phase 2b) |
| Waves | 6 waves for 12 BCs | 7 waves for 15 modules (§7) |
| Known contract defects | found in the old 12 packages | replaced by **known gaps in the current inputs** (§7.2) |

---

## 1. Design principles (why the pipeline looks like this)

1. **Gates are scripts, not agents.** Anything with a yes/no answer
   (does it compile, do the tests pass, is coverage ≥ 85%, are the layering
   rules followed, did a locked test change) is checked by a script that
   returns an exit code. Agents read the script output; they never *report*
   a pass. An LLM saying "all tests pass" is not evidence.
2. **The builder never marks its own work.** Acceptance tests are written by
   a different agent *before* the code, then **locked** (hashed). The builder
   may add unit tests but may not edit, skip or delete a locked test. The
   gate fails if a locked file's hash changes.
3. **Fresh context per role.** Reviewers get the diff, the package and the
   gate output. They never see the builder's reasoning, so they do not inherit
   its assumptions.
4. **Machine-check the architecture once; review judgement per module.**
   Layering, "contracts depends on nothing", "no module reads another
   module's tables" are written once as **ArchUnit** tests (fitness functions)
   in Phase 1. The architect agent then reviews only what a script cannot
   judge: aggregate boundaries, where an invariant lives, event shapes.
5. **Contracts first.** Every module's `contracts` layer (integration events
   and public API interfaces) is built for all 15 modules before any module's
   internals. Downstream modules then build against real interfaces and
   stub the upstream behaviour.
6. **Environment first.** The local environment (PostgreSQL container, build
   and test scripts) exists from day 0, because §13.3 integration tests need
   a real database (Testcontainers). Deployment is not the last step; it
   happens at the end of every wave.
7. **Bounded loops.** Every fix loop has a budget. When it runs out, the
   orchestrator stops that slice and escalates to the human instead of
   letting agents argue.
8. **State lives in files.** Agents hand over through files in `build/`,
   never through the conversation. Any session can resume from `build/`.
9. **Human gates at phase and wave boundaries**, not on every slice.
10. **The design is the source of truth for the domain.** Aggregates,
    invariants and events come from `Vault/Design/Tactical-Design-Phase1.md`.
    Any change to them goes through `build/questions.md`, never silently
    into code.

---

## 2. Roles

Agent definitions live in `../.claude/agents/<name>.md` (pipeline root). Each
brief below is the contract; the agent file holds the full prompt.

| # | Agent | Writes | Reads | Must not |
|---|---|---|---|---|
| 0 | **Orchestrator** (main session) | `build/state.json`, `build/BUILD_LOG.md`, `HANDOVER.md` | everything in `build/` | write code or tests |
| 1 | `planner` | `build/plan/BC-NN.slices.md`, `build/questions.md`, **draft packages in Phase 0b** (`build/design/packages/*.md`) | package, stories, context map, Tactical Design | write code |
| 2 | `platform-engineer` (DevOps) | build files (`pom.xml` / `build.gradle`), host skeleton, `docker-compose.yml`, `scripts/*`, deploy | Foundations §1, §4, §7 | write domain code |
| 3 | `architect` | ArchUnit tests (Phase 1), `build/design/Saga_Catalog.md` (Phase 2b), `build/reviews/*.arch.md`, **Foundations draft in Phase 0b** | Foundations, package, context map, event map, diff | edit production code |
| 4 | `test-designer` (QA) | acceptance + integration tests (red) in `tests/modules/**` and `tests/kernel/**`, `build/trace/BC-NN.md` | package §13–14, stories | write production code |
| 5 | `test-auditor` (QA review) | `build/reviews/*.tests.md` (the orchestrator then runs `gate.sh lock`) | tests, trace matrix, mutation report | write production code or tests |
| 6 | `builder` (coder, TDD) | production code, its own unit tests in `src/modules/<m>/{domain,application}/src/test/java` | package, slice plan, locked tests | edit locked tests or arch tests |
| 7 | `code-reviewer` | `build/reviews/*.code.md` only | diff, package, Foundations, gate output | edit code or tests |
| 8 | `integration-engineer` | cross-module tests in `tests/system/`, host composition root (`src/host/**`) | event map, context map, saga catalog | edit module internals |
| — | **runner** (not an agent) | `build/gates/*.log` | — | — |

---

## 3. Layout

```
agentic-workshop/                         ← pipeline root (run Claude Code here)
  BUILD_ORCHESTRATOR.md                   ← original playbook (unchanged)
  .claude/agents/*.md                     ← agent definitions (8)
  srs-doc/                                ← working copies of the design (source of Vault/)

agentic-workshop/jobsite/                 ← PROJECT_ROOT
  BUILD_ORCHESTRATOR.md                   ← this file
  HANDOVER.md                             ← human-readable state
  Vault/                                  ← inputs, read-only for every agent
    Design/  Stories/  SRS/  Handover_Packages/  README.md
  build/
    state.json                            ← status of every phase, wave, module and slice
    BUILD_LOG.md                          ← one dated line per event
    questions.md                          ← open questions (BLOCKING / DEFAULTABLE)
    design/                               ← Saga_Catalog.md, draft packages (Phase 0b)
    plan/BC-NN.slices.md
    trace/BC-NN.md
    locks/tests.lock
    reviews/BC-NN.S##.{code,arch,tests}.md
    gates/BC-NN.S##.<gate>.log
  src/
    host/                                 ← Spring Boot application, composition root
    building-blocks/                      ← shared kernel
    modules/<module>/
      domain/          src/main/java/org/jobsite/<pkg>/domain/{model,event,service,policy,repository,port}
                       src/test/java      ← builder's TDD unit tests
      application/     src/main/java/org/jobsite/<pkg>/application/{command,query,subscriber,process}
                       src/test/java      ← builder's TDD unit tests
      infrastructure/  src/main/java/.../infrastructure/{persistence,messaging,adapter}
                       src/main/resources/db/migration   ← Flyway, one schema per module
      api/             src/main/java/.../api             ← REST controllers, DTOs
      contracts/       src/main/java/.../contracts/{events,api}
  tests/
    kernel/                               ← locked shared-kernel tests (Phase 1.3)
    architecture/                         ← ArchUnit tests (Phase 1.2)
    modules/<module>/{acceptance,integration}/   ← LOCKED tests (test-designer)
    system/                               ← cross-module and saga tests
  scripts/gate.sh                         ← single entry point for all gates (§6)
  docker-compose.yml                      ← written in Phase 1.1
```

**Lock rule:** everything under `tests/kernel/` and `tests/modules/**` is
hashed by `gate.sh lock`. Nothing under `src/**/src/test/` is locked.

---

## 4. Unit of work: the slice

A **slice** is one use case taken through every layer: one command or query
(from package §10), the domain behaviour it needs (§5–7), its persistence
(§11), its endpoint (§12) and the acceptance criteria it satisfies (§14.2).
§14.1 of every package is the worked example of a slice.

- A whole module is too big for one agent context and gives no early feedback.
- One story is the wrong cut: stories are written per SRS section, not per
  module (see `Vault/Stories/Bounded-Contexts-Phase1.csv`), and one story can
  span modules.
- The `planner` cuts each package into 4–10 slices. **Slice 0 of every module
  is always the domain core**: aggregates, value objects, domain services,
  policies and the state machine, with no I/O. Later slices add one use case
  each.
- For the two Core modules (BC-09 cv-job-analysis, BC-11 matching), slice 0
  also includes the pure domain services (`MatchScoringService`,
  `SkillNormalizer` behind its port) and every policy from Tactical Design
  §4.4 and §5.5, because that is where the business rules live.

---

## 5. Phases

### Phase 0 — Preflight (orchestrator + human)

1. Check `build/questions.md` section A (Target Stack). **If any of
   Q-STACK-01…05 (Java version, Spring Boot version, build tool, database,
   broker) is unanswered, stop and ask the human.** Nothing else may start.
   Record the answers in `build/state.json` → `stack`.
2. Check that `Vault/Handover_Packages/` holds `00-Shared-Foundations.md` and
   all 15 `BC-NN-*.md` files. If not, run **Phase 0b** before step 3.
3. Dispatch `planner` (one instance) to read every package's appendix of open
   questions, `Vault/Design/Tactical-Design-Phase1.md` §20 and the event map
   §8, and update `build/questions.md`, marking each question BLOCKING or
   DEFAULTABLE.
4. Confirm the wave plan in `build/state.json` (see §7).
5. **Human gate G0:** the human confirms the stack, approves the packages,
   answers BLOCKING questions or accepts deferring the affected slices, and
   approves the waves.

### Phase 0b — Derive the handover packages (new)

The original pipeline received its packages. Here they must be written from
the design first.

1. `architect` drafts `build/design/packages/00-Shared-Foundations.md` with:
   §1 Target Stack (from the G0 answers), §4 layering and dependency rules
   (Tactical Design §2, §18), §5 shared kernel (Tactical Design §3, plus
   Entity / AggregateRoot / ValueObject / Result / Error / typed IDs),
   §6 events (envelope §2.1, outbox, inbox, ordering; §6.4 one schema per
   module and no cross-schema foreign keys), §7 local environment.
2. `planner` drafts one package per module,
   `build/design/packages/BC-NN-<module>.md`, in parallel (max 4 at once),
   with the fixed section numbers every later step relies on:

   | § | Content | Main source |
   |---|---|---|
   | 5–7 | aggregates, entities, value objects, invariants, domain services, policies | Tactical Design section for the module |
   | 8 | events: §8.1 published, §8.2 consumed | Event Map §2–3 |
   | 9 | integration: §9.1 events consumed, §9.2 APIs called, §9.3 public API exposed | Event Map §3, §6; Tactical Design ports |
   | 10 | commands and queries | Tactical Design command tables |
   | 11 | persistence (tables, schema) | aggregates + repositories |
   | 12 | REST endpoints | commands/queries + stories |
   | 13 | test cases: §13.1 unit, §13.2 application, §13.3 integration | invariants + ACs |
   | 14 | §14.1 worked slice, §14.2 acceptance criteria | `Vault/Stories/user-stories/US-*.md` for the module |
   | App. | open questions | `build/questions.md` |

3. `architect` cross-reads all drafts against the event map (every consumed
   event has exactly one publisher; every called API is exposed by some
   module). Findings go to `build/questions.md`.
4. **Human approves the packages at G0.** On approval, the orchestrator copies
   them into `Vault/Handover_Packages/` and logs it. From then on they are
   read-only like the rest of `Vault/`.

### Phase 1 — Foundation (run sequentially; each step depends on the last)

| Step | Agent | Output | Gate |
|---|---|---|---|
| 1.1 | `platform-engineer` | `git init` (worktrees, per-step commits and wave merges need git), multi-module build (`pom.xml` / `settings.gradle`) with the 5 layer modules for **one empty module** plus `host`, `building-blocks`, `tests/*`; `docker-compose.yml` (PostgreSQL); real `scripts/gate.sh`; Spring Boot Actuator health endpoint | `gate.sh build`; `docker compose up` and `GET /actuator/health` returns 200 |
| 1.2 | `architect` | ArchUnit tests encoding Foundations §4 (dependency rule domain ← application ← infrastructure/api; `contracts` depends on nothing but the JDK; only `infrastructure` touches JPA/JDBC/Spring Data; a module sees only other modules' `contracts`) and §6.4 (no cross-schema foreign keys, checked on the Flyway migrations) | tests run and pass on the skeleton; a deliberately broken sample fails them |
| 1.3 | `test-designer` | tests in `tests/kernel/` for the shared kernel (Foundations §5) and for outbox, inbox and domain-event dispatch (§6.1–6.3) | tests are red for the right reason; `gate.sh lock KERNEL`. These test the kernel's **public behaviour**, not its internals, so writing them first does not dictate the design. This is the one exception to the rule in 3.2. |
| 1.4 | `builder` | `building-blocks`: Entity, AggregateRoot, ValueObject, Result, Error, strongly typed IDs (records), command/query dispatch, outbox relay, inbox guard | `gate.sh all` |
| 1.5 | `code-reviewer` + `architect` (parallel) | reviews | no blocking findings |

**Human gate G1:** the human looks at the kernel and the architecture tests.
Every later module copies these patterns, so mistakes here multiply by 15.

### Phase 2 — Contracts for all 15 modules

1. Dispatch `builder` per module, in parallel (up to 4 at once), to write
   only the `contracts` layer: integration events from package §8.1 (Java
   records) and the public API interface from §9.3.
2. `architect` cross-checks all 15 against `Vault/Stories/Event-Map-Phase1.md`
   and each package's §9.1–9.2: every consumed event has exactly one
   publisher, names and payloads match, every called API is exposed by some
   module. Mismatches go to `build/questions.md`.
3. `gate.sh build arch`. There are no behaviour tests in this phase, because
   contracts have no behaviour. The architect's cross-check
   (`build/reviews/contracts.arch.md`) is the quality gate.
4. **Event versioning policy** (Q-PROC-01): the event map's envelope has a
   `version` field but no policy (additive-only vs `EventNameV2`). The human
   decides it at G2, before the contracts are locked.

### Phase 2b — Saga design (`build/design/Saga_Catalog.md`)

The Tactical Design §16 and the Event Map §4 describe these cross-module
processes, but only as chains. No package owns their steps end to end.

| Saga | Trigger | Chain (summary) | Source |
|---|---|---|---|
| **AccountDeletion** | `AccountDeletionRequested` (#8) | every module holding seeker data purges and acknowledges → JSP marks `DELETED` → NTF confirms | TD §16.1 |
| **EmployerVerification** | `EmployerActivated` (#20) | auto registry check → `EmployerVerified` or `EmployerVerificationFailed` → manual review in BO → decision | TD §7.2, §16.2; EM §4.4 |
| **ResumeIntake** | `ResumeUploaded` (#3) | parse → `ResumeParsed` / `ResumeParsingFailed` → seeker review → `SeekerMatchingProfileUpdated` → re-match | TD §16.4; EM §4.1 |
| **JobPublicationToMatching** | `JobPublished` (#22) | analyze → `JobRequirementProfileUpdated` → rank → `ShortlistGenerated` / `MatchGenerated`; index + saved-search check in parallel | TD §16.3; EM §4.2 |
| **PartnerJobIngest** | partner file / feed | translate → `JobImportedFromPartner` (#35) → JP creates/updates posting → `JobPublished` | TD §10; EM §4.3 |
| **ModerationAction** | admin command | `ModerationActionRecorded` → command to owner → `JobSuspended` / `EmployerDeactivated` → downstream hide/notify | TD §13; EM §4.6 |
| **AccountDeactivationCascade** | `JobSeekerDeactivated` (#9) / `EmployerDeactivated` (#21d) | exclude from matching and search; pause employer's postings; notify | EM §2 |

1. `architect` writes `build/design/Saga_Catalog.md`. For each saga it
   records: the trigger, the steps, which module owns each step (as an event
   handler in that module, or as a process manager in a named module), choreography
   or orchestration, compensation for each failure, the timeout, and the end
   state. **AccountDeletion must be an orchestrated process manager with
   completion tracking** (legal requirement, NFR-33/37).
2. For each step that no package owns, the saga catalog names the owning
   module. The planner includes those steps in that module's slice plan as
   slices marked `SAGA`. The test-designer writes their tests from the saga
   catalog, the same way as for package ACs.
3. **Human gate G2 also approves the saga catalog.** If the human prefers, it
   is copied into `Vault/Stories/Saga_Catalog.md` next to the event map.

**Human gate G2:** confirm or decide on any contract mismatch, the event
versioning policy and the saga catalog.

### Phase 3 — Modules, wave by wave

Waves come from the dependency order in §7. Modules in one wave are built in
parallel, **each in its own git worktree** (`isolation: "worktree"`), so they
cannot overwrite each other. Upstream modules that are not built yet are
replaced by stubs that implement their `contracts` interfaces.

For each module, run the **module pipeline**:

```
planner ─► test-designer ─► test-auditor ─► [lock] ─► for each slice:
                                                        builder (TDD)
                                                          ─► gate.sh all
                                                          ─► code-reviewer ∥ architect
                                                          ─► fix loop (max 3)
                                                     ─► mutation gate ─► test-auditor
                                                     ─► module done
```

**3.1 Plan** — `planner` writes `build/plan/BC-NN.slices.md`: slices in
order, for each the commands/queries, domain elements, tables, endpoints,
ACs from §14.2 and test cases from §13 it covers, `SAGA` steps from the saga
catalog, and the stubs it needs.

**3.2 Specify (red)** — `test-designer` writes, for the whole module:
- application-level acceptance tests (JUnit 5) in
  `tests/modules/<module>/acceptance/` for every AC in §14.2 and every case in
  §13.2, with ports replaced by test doubles;
- integration tests in `tests/modules/<module>/integration/` for every case in
  §13.3 (Testcontainers PostgreSQL);
- `build/trace/BC-NN.md`: each AC and each §13 case → test name(s); story
  ACs from `Vault/Stories/user-stories/US-*.md` that the package does not
  cover are listed as **gaps**, not silently added.

Domain unit tests (§13.1) are **not** written here. They are the builder's TDD
inner loop. Writing them in advance would force a design on the builder.

**3.3 Audit the tests** — `test-auditor` checks, with fresh context:
- every AC and every §13 case has at least one test (trace matrix complete);
- every test **fails** now, and fails because the behaviour is missing
  (missing type, not-implemented, wrong result), not because of a broken
  fixture or a typo — it runs `gate.sh red BC-NN` and reads the output;
- tests assert observable behaviour (results, errors, events, rows), not
  internal calls (no Mockito `verify` on internals), so they survive
  refactoring;
- error codes, HTTP statuses and event names match the package exactly.

Findings go back to `test-designer` (max 2 loops). Then the orchestrator runs
`gate.sh lock BC-NN`, which records the hashes in `build/locks/tests.lock`.

**3.4 Build, slice by slice** — `builder` gets one slice: the package, the
Foundations file, the slice plan, the locked tests for that slice. It works
**inside-out with TDD**: write a failing domain unit test → make it pass →
refactor; then the application handler until the slice's locked acceptance
tests pass; then persistence (JPA entities/mappers + Flyway migration) until
the integration tests pass; then the REST endpoint. It commits after each
green step. It finishes by running `gate.sh all BC-NN` and returning the gate
summary.

**3.5 Gate** — the orchestrator runs `gate.sh all BC-NN` itself (it does not
trust the builder's copy). Fail → back to the builder with the log.

**3.6 Review (parallel, fresh context)**
- `code-reviewer`: correctness against the package (invariants enforced in
  the aggregate, `Result` instead of exceptions for expected failures, UTC
  `Instant`s, idempotent handlers, outbox written in the same transaction),
  readability, test quality of the builder's own unit tests.
- `architect`: aggregate boundaries and invariants match §5–6 and the
  Tactical Design; domain events match §8; ports match §9; nothing leaks
  across modules in ways ArchUnit cannot catch (e.g. sharing a DTO by
  copy-paste); fairness and privacy policies (TD §5.5) are enforced where the
  design puts them.

Each writes findings as `BLOCKING` / `SHOULD` / `NIT` with file and line.
Only `BLOCKING` findings start a fix loop.

**3.7 Fix loop** — builder fixes BLOCKING findings → gate → reviewers recheck
**only their own previous findings**. Budget: 3 review loops per slice. The
gate-failure loop has its own separate budget (§9). When a 4th loop would be
needed, the orchestrator marks the slice `ESCALATED` in `state.json`, writes
the disagreement to `build/questions.md`, and moves on to the next
independent slice.

**3.8 Mutation gate (per module, after the last slice)** — `gate.sh mutation
BC-NN` runs **PIT** on `domain` and `application`. Threshold: ≥ 70% mutation
score (raise later; for the Core modules BC-09 and BC-11, target ≥ 80%).
`test-auditor` reads the surviving mutants and asks `test-designer` for the
missing tests; the builder does not write them. The test-designer kills a
mutant at application level where it can. Where only a domain test can reach
it, the test-designer may write one in a file named `*MutationTest.java`
under `tests/modules/<module>/acceptance/`, so it stays separate from the
builder's TDD tests and is locked.

**3.9 Module done** when: all slices `DONE`, `gate.sh all` green, JaCoCo
coverage ≥ 85% on `domain` + `application`, mutation threshold met, no open
BLOCKING findings, lock file unchanged, trace matrix has no uncovered AC.

### Phase 4 — Wave integration (after every wave)

1. Merge the wave's worktrees into the main branch, one at a time, running
   `gate.sh all` after each merge.
2. `integration-engineer` writes system tests in `tests/system/` for the
   flows that now have both ends built: each integration event from
   `Event-Map-Phase1.md` published by one module and consumed by another
   (delivered through the real outbox relay and inbox), and each saga whose
   participants are all built (happy path and every compensation path).
3. `integration-engineer` replaces the stubs of modules that are now built
   with the real modules. It edits **only the host composition root**
   (`src/host/**`), then re-runs everything.
4. `platform-engineer` deploys the wave: `docker compose up --build`, runs
   Flyway migrations for every built module, runs the smoke script (health +
   one happy path per built module).
5. **Human gate G-wave:** the human sees the wave report (what was built,
   test counts, mutation scores, escalations, gaps) and approves the next wave.

### Phase 5 — Release candidate

1. `integration-engineer` writes end-to-end journeys from the stories, for
   example:
   - register seeker → OTP → Level-2 profile → upload CV → review parse →
     recommendations appear (US-05…11, US-25);
   - employer registers → OTP → verification (auto stub → manual) → publishes
     job → shortlist ready (US-28…31, US-36, US-44);
   - seeker deletes account → removed from every module (US-16);
   - *(if BC-13 is confirmed)* apply → employer shortlists → seeker notified.
2. `platform-engineer` does a clean deploy from an empty database and runs
   the full suite against it.
3. The orchestrator writes `build/RELEASE_REPORT.md`: per module, ACs covered,
   coverage, mutation score, open gaps, escalations, deferred slices.

---

## 6. Gates (`scripts/gate.sh`)

A stub exists now (every gate fails with `exit=2`). The `platform-engineer`
replaces it in step 1.1 for the declared stack. Each subcommand exits
non-zero on failure and writes a log to `build/gates/`. Several subcommands
may be given in one call (`gate.sh build arch`); they run in order and stop
at the first failure. Every run ends with a line
`GATE <name> <PASS|FAIL> exit=<code>`, which is the only thing the
orchestrator trusts.

| Command | Checks | Java tooling (default, confirm at G0) |
|---|---|---|
| `gate.sh build` | compiles, formatter and linter clean | `mvn -q verify -DskipTests` (or Gradle), Spotless, Checkstyle/Error Prone |
| `gate.sh unit [BC]` | domain + application unit tests | Surefire / JUnit 5 on `src/modules/<m>/{domain,application}` |
| `gate.sh arch` | architecture tests (Phase 1.2) | ArchUnit in `tests/architecture` |
| `gate.sh integration [BC]` | integration tests against the database container | Failsafe + Testcontainers PostgreSQL |
| `gate.sh coverage [BC]` | ≥ 85% line coverage on domain + application | JaCoCo `check` |
| `gate.sh locked` | every hash in `build/locks/tests.lock` still matches; no locked test is `@Disabled` | `sha256sum -c` + grep for `@Disabled` / `assumeTrue(false)` |
| `gate.sh red BC` | runs the module's new locked tests and expects them to **fail**; reports any that pass already | Surefire/Failsafe on `tests/modules/<m>`, inverted result |
| `gate.sh lock BC\|KERNEL` | records hashes of `tests/modules/<m>/**` (or `tests/kernel/**`) | `sha256sum` → `build/locks/tests.lock` |
| `gate.sh mutation BC` | mutation testing on domain + application | PIT (pitest) |
| `gate.sh all [BC]` | build, arch, locked, unit, integration, coverage | — |
| `gate.sh smoke` | health and one happy path per deployed module | `curl` against `docker compose` |

`BC` is the module number from `build/state.json` (`BC-01` … `BC-15`); the
script maps it to the folder name.

---

## 7. Modules, waves and dependency order

### 7.1 Modules

| BC | Module folder | Java package | Type | Tactical Design § |
|---|---|---|---|---|
| BC-01 | `identity-access` | `org.jobsite.identityaccess` | Generic (port + Keycloak adapter) | §15 |
| BC-02 | `taxonomy` | `org.jobsite.taxonomy` | Supporting | §11 |
| BC-03 | `document-language` | `org.jobsite.documentlanguage` | Generic (ports + adapters) | §15 |
| BC-04 | `job-seeker-profile` | `org.jobsite.jobseekerprofile` | Supporting | §6 |
| BC-05 | `employer` | `org.jobsite.employer` | Supporting | §7 |
| BC-06 | `content` | `org.jobsite.content` | Generic (CMS adapter) | §15 |
| BC-07 | `job-posting` | `org.jobsite.jobposting` | Supporting | §8 |
| BC-08 | `partner-integration` | `org.jobsite.partnerintegration` | Supporting (ACL) | §10 |
| BC-09 | `cv-job-analysis` | `org.jobsite.cvjobanalysis` | **Core** | §4 |
| BC-10 | `activity-tracking` | `org.jobsite.activitytracking` | Supporting | §12 |
| BC-11 | `matching` | `org.jobsite.matching` | **Core** | §5 |
| BC-12 | `job-discovery` | `org.jobsite.jobdiscovery` | Supporting | §9 |
| BC-13 | `application-tracking` | `org.jobsite.applicationtracking` | Supporting (**conditional**, Q-SCOPE-01) | §14 |
| BC-14 | `back-office` | `org.jobsite.backoffice` | Supporting | §13 |
| BC-15 | `notification` | `org.jobsite.notification` | Generic (gateway + policy) | §15 |

**Generic modules stay thin.** For BC-01, BC-03, BC-06 and BC-15 the package
defines only the port, the adapter and the policy layer (e.g. which event
sends which message). The pipeline still applies, but slice plans are short
(2–4 slices) and slice 0 is the port contract, not a domain model.

### 7.2 Waves

This order was derived on 2026-11-26 from the Event Map §3 and §6
(synchronous calls) and the ports in the Tactical Design. Build a module only
after its **synchronous** dependencies (the APIs it calls) are built. Event
dependencies are handled by contracts and stubs.

| Wave | Modules (built in parallel) | Why here |
|---|---|---|
| 0 | Shared kernel (Phase 1) + contracts for all 15 (Phase 2) | everything depends on these |
| 1 | BC-01 identity-access, BC-02 taxonomy, BC-03 document-language | upstream OHS / generic ports; no sync dependencies |
| 2 | BC-04 job-seeker-profile, BC-05 employer, BC-06 content | call IAM provisioning, `TaxonomyReader`, `DocumentStore`; employer calls the `GovernmentRegistry` port (stub adapter) |
| 3 | BC-07 job-posting, BC-08 partner-integration | job-posting calls employer (owner check) and taxonomy; partner-integration feeds job-posting by event and shares `SchemaOrgCompliance` |
| 4 | BC-09 cv-job-analysis, BC-10 activity-tracking | CVA reads JSP and JP (`SeekerProfileReader`, `JobPostingReader`), TAX and DLS; activity only consumes |
| 5 | BC-11 matching | core; builds its projections from CVA, JSP, JP, EMP and ACT events; no sync calls in the scoring loop |
| 6 | BC-12 job-discovery, BC-13 application-tracking* | discovery calls matching (ranked results) and CVA (`QueryUnderstanding`) synchronously; applications call JSP/JP |
| 7 | BC-14 back-office, BC-15 notification | back-office sends synchronous commands to every owner; notification only consumes, so every event has a real publisher by then |

\* BC-13 is `BLOCKED` in `state.json` until Q-SCOPE-01 is answered. If it is
out of scope, wave 6 runs with BC-12 only and the Phase 5 "apply" journey is
dropped.

**Cycles.** These pairs depend on each other in both directions. In every
case at least one link is an integration event, so the earlier module
consumes the later one's event through its contracts type, tested by
publishing the event directly, and re-tested end to end in Phase 4 of the
later wave.

| Pair | Sync link | Event link back |
|---|---|---|
| 04 JSP ↔ 09 CVA | CVA → JSP `SeekerProfileReader` | `ResumeParsed`, `ResumeParsingFailed` → JSP |
| 07 JP ↔ 09 CVA | CVA → JP `JobPostingReader` | `JobPublished`, `JobUpdated` → CVA |
| 05 EMP ↔ 07 JP | JP → EMP owner check | `EmployerDeactivated` → JP |
| 02 TAX ↔ 04 / 07 | JSP, JP → `TaxonomyReader` | `TaxonomyUpdated` → JSP, JP |
| 11 MR ↔ 12 JD | JD → MR ranked results | (JD events reach MR only through ACT) |
| 11 MR ↔ 13 APP | — | `JobApplied`, `CandidateHired` → MR |
| 14 BO ↔ all owners | BO → owner commands | `EmployerVerificationFailed`, `MatchingWeightsChanged`, `PartnerOnboarded` → BO |

### 7.3 Known gaps in the current inputs (resolve in Phase 0b / Phase 2)

These were found by cross-reading the Tactical Design against the Event Map
on 2026-11-26. The architect turns each one into a decision in
`build/questions.md`. The human decides them at G0 or G2. **None of them may
be silently "fixed" by a builder.**

1. **No event tells JSP or EMP that the OTP was verified.** IAM verifies the
   OTP (US-06, US-29), but the event map has no IAM → JSP/EMP event, so
   `ActivateJobSeeker` and `EmployerActivated` have no trigger. Decide: an
   IAM event (e.g. `UserAccountActivated`), or a synchronous call from the
   JSP/EMP activation endpoint to IAM. **Blocks** the activation slices of
   BC-01, BC-04, BC-05.
2. **Account deletion acknowledgments are not in the event map.** TD §16.1
   expects a `SeekerDataPurged(context)` acknowledgment from CVA, MR, JD,
   ACT, APP, IAM and DLS. The event map has only `AccountDeletionRequested`.
   **Blocks** the AccountDeletion saga.
3. **`Suspended` job status** (TD §8, D6) is not in the SRS status list or the
   event map's status text, but `JobSuspended` (#28) exists. Confirm the state
   (Q-DOM-03).
4. **`JobPublished` is reused** for publish, resume, renew, reinstate and
   partner import (TD §8.1). Consumers must treat it as an idempotent upsert.
   Decide whether to keep one event or add `JobResumed` / `JobReinstated`.
5. **Notification has IDs but no contact data.** Events carry IDs only
   (Event Map §1, NFR-39). BC-15 needs a synchronous lookup of
   email/mobile/language (IAM or JSP/EMP). That call is missing from Event
   Map §6.
6. **Notification channel rules** (SMS vs email vs in-app per event) are
   undecided (Q-DOM-04). **Blocks** BC-15 channel slices.
7. **Partner delivery channel in Phase 1** is undecided (Q-DOM-02). Default:
   file/CSV import behind `PartnerJobFeed`.
8. **Behavior consent** (Q-DOM-09) has no owner field yet. If opt-in, JSP
   needs a consent setting and an event for ACT.
9. **Employer users vs employer.** IAM holds user accounts; EMP holds the
   company. Which users act for which employer (needed for ownership checks
   and "talent pool visible only to my company") is not modeled. Decide in
   BC-01/BC-05 packages.

Rule for G2: **the publisher's package is the source of truth** for names and
payloads, unless the human decides otherwise. Consumers adapt. Where a
consumer needs a field the publisher does not send, either the publisher's
contract is extended (additive) or the consumer calls the publisher's API.

---

## 8. Orchestrator loop

```
read build/state.json (create it in Phase 0 if missing)
loop:
  next = first item whose dependencies are DONE and status is TODO
  if next is a human gate: write the gate report, ask the human, stop
  dispatch the agent(s) for next  — parallel where §5 says so, max 4 at once
  when an agent returns:
     run the gate the step names (never trust the agent's own report)
     update state.json, append to BUILD_LOG.md
     on failure: re-dispatch with the gate log, decrement the loop budget
     on budget exhausted: mark ESCALATED, add to questions.md, continue elsewhere
  after each wave: update HANDOVER.md
```

### Brief template for every dispatch

Each agent gets a **minimal brief**, not the conversation:

```
ROLE: <agent name>  (definition: .claude/agents/<name>.md at the pipeline root)
PROJECT_ROOT: /Users/istyakrana/agentic-workshop/jobsite   (all paths below are relative to it)
TARGET: BC-NN <module>, slice S## <title>          (or: phase step)
READ:   Vault/Handover_Packages/00-Shared-Foundations.md
        Vault/Handover_Packages/BC-NN-<module>.md  §<sections>
        build/plan/BC-NN.slices.md  (slice S##)
        <locked tests, diff, gate log, previous findings — as relevant>
WRITE:  <exact paths>
DECIDED: stack = <from state.json>; <answers from questions.md that apply>; <stubs to use>
DONE WHEN: <the gate command that must pass>
RETURN: ≤ 200 words — what changed (files), gate command + exit code, anything blocked
```

### Status values in `state.json`

`TODO` → `IN_PROGRESS` → `REVIEW` → `DONE`, or `BLOCKED` (waiting for a
human answer) or `ESCALATED` (loop budget exhausted).

---

## 9. Budgets and stop rules

| Loop | Budget | On exhaustion |
|---|---|---|
| planner/architect ↔ human on draft packages (Phase 0b) | 2 per package | escalate |
| test-designer ↔ test-auditor | 2 | escalate |
| builder ↔ gate (same failure), per slice | 3, separate from the review budget | escalate with the log |
| builder ↔ reviewers | 3 | escalate with both sides' arguments |
| mutation fix | 2 | record the score, escalate if < threshold |
| parallel agents | 4 at once | queue |

Stop the whole build and ask the human when: any Q-STACK-01…05 is
unanswered; the handover packages are not approved; an architecture test
needs changing (only the human may approve that); a locked test is wrong
(only the human may unlock, with `gate.sh lock` re-run and the reason
logged); two modules disagree about a contract; a change to an aggregate,
invariant or event from the Tactical Design is needed.

---

## 10. What the human decides

- The Target Stack details (Phase 0).
- Approval of the derived handover packages (Phase 0b, G0).
- BLOCKING open questions, including Q-SCOPE-01 (Application Tracking).
- The known gaps in §7.3 and any contract mismatches (Phase 2).
- The event versioning policy and the saga catalog (G2).
- Unlocking a test or changing an architecture rule.
- Escalated slices.
- Each wave gate.

---

## 11. Starting and resuming

- **Start:** from `/Users/istyakrana/agentic-workshop`, say
  *"Read `jobsite/BUILD_ORCHESTRATOR.md` and run the build."* The orchestrator
  begins at Phase 0.
- **Resume:** the orchestrator reads `build/state.json` and `BUILD_LOG.md`,
  re-runs `gate.sh all` to confirm the recorded state is true, and continues
  from the first non-`DONE` item.
- **Partial run:** "Run Phase 3 for BC-07 only" — allowed if its dependencies
  are `DONE` or stubbed.
