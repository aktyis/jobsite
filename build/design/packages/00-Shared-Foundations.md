# 00 — Shared Foundations — Handover Package

| Field | Value |
|---|---|
| Scope | Cross-cutting contract for all 15 modules, the shared kernel (`src/building-blocks`), the host and the test suites |
| Author | `architect` (Phase 0b step 1) |
| Status | **REVISED (BC-11 erratum, 2026-12-23)**; copied to `Vault/Handover_Packages/00-Shared-Foundations.md` after final human approval at G0 (and again after the G2 errata and the wave 1 decisions) and the BC-01 erratum (2026-12-08) |
| Date | 2026-11-28 (revised 2026-11-30; G2 errata 2026-12-03; wave 1 decisions 2026-12-03; BC-01 erratum 2026-12-08) |
| Sources | `BUILD_ORCHESTRATOR.md` §1, §3, §5, §6, §7 · `build/state.json` · `build/questions.md` §F, §G, §H · `build/reviews/P0b.cross-read.arch.md` · `Vault/Design/Tactical-Design-Phase1.md` (TD) §2, §3, §15–§19 · `Vault/Stories/Event-Map-Phase1.md` (EM, re-synced 2026-11-30, events #1–#53) §1, §5, §6, §7, §8 · `Vault/Stories/user-stories/README.md` "Global Definition of Done" |
| Cited by | every `BC-NN-*.md` package, `platform-engineer` (§1, §4, §7), `architect` Phase 1.2 (§4, §6.4), `test-designer` Phase 1.3 (§5, §6.1–6.3), `builder` Phase 1.4 (§5, §6) |

### Revision log (2026-12-23, Phase 5 erratum P3-PH5-A)

Status: REVISED. Scope: BC-01 `IdentityProvider` split (section 2 dependency row of BC-14; rows of BC-04 and BC-05 keep `IdentityProvider` for their four provisioning methods). The seven admin methods now live in the staff-only `IdentityAdministration` (R26: used only by BC-14, the owner and the host). Text only; section numbers unchanged.

### Revision log (2026-12-23, BC-15 erratum)

Status: REVISED. Scope: §6.2 item 2 (architect review BC-15 B1; plan rule 6 / Q-BC15-P12, corrected from four to six). Text only; section numbers unchanged.

- **§6.2 item 2:** six named multi-aggregate exceptions for BC-15 notification: dispatch of one source event, seeker deletion on #8, deletion completion on #53, deletion snapshot erase, digest send, mark all read.

### Revision log (2026-12-23, BC-14 erratum)

Status: REVISED. Scope: §6.2 (BC-14 plan rule 7, Q-BC14-P03). Text only; section numbers unchanged.

- **§6.2 item 2:** new named multi-aggregate exception "BC-14 back-office: all `AdminAuditEntry` steps of one admin action (one `correlationId`) plus at most one `ModerationCase` or `SystemSetting`", bound: one admin action.
- **§6.2 item 2 (clause, architect review BC-14 S-1):** non-aggregate work items and read models written by the same action (verification queue entry, admin follow-up) are not counted against the row.

### Revision log (2026-12-23, BC-12 erratum)

Status: REVISED. Scope: §1.1, §1.3, §6.2 (BC-12 architect review B1; human decision at BC-12 review, 2026-12-23). Text only; section numbers unchanged.

- **§6.2 item 2:** three named multi-aggregate exceptions for BC-12: alert state change on #9/#48 (one seeker), seeker purge on #8 (one seeker), alert fan-out of one published job on #22 (one job, at most `jobsite.job-discovery.alerts.max-per-job`, default 1000).
- **§1.1 / §1.3:** the OpenSearch adapter is a thin `java.net.http` + Jackson REST client; `opensearch-java` and `httpclient5` rows removed. Follow-up: remove the two unused catalog entries from `gradle/libs.versions.toml`.

### Revision log (2026-12-23, BC-13 erratum)

Status: REVISED. Scope: §6.2 (BC-13 architect review B1). Text only; section numbers unchanged.

- **§6.2 item 2:** new named multi-aggregate exception "BC-13 application-tracking: seeker purge on #8 (all applications of the seeker, their `profile_snapshot` rows, the seeker's `applicant_visibility` row and the `purged_seeker` tombstone)", bound: one seeker. `ApplicationClosureWorker` closes one application per transaction and #9/#48 write one `applicant_visibility` row, so neither needs an exception.

### Revision log (2026-12-23, BC-11 erratum)

Status: REVISED. Scope: §6.2 (`build/plan/BC-11.slices.md` rule 6c, Q-BC11-P12; exception accepted at G0 §I BC-11 C-1). Text only; section numbers unchanged.

- **§6.2 item 2:** new named multi-aggregate exception "BC-11: recommendations of one seeker (weekly issue of at most 10; open recommendations of one seeker-job pair on #40 / dismiss) in one transaction", bound: one seeker. The "until decided" note in BC-11 App. C-1 is stale. Needs the orchestrator copy to `Vault/Handover_Packages/00-Shared-Foundations.md`.

### Revision log (2026-12-08, BC-01 erratum)

Status: REVISED. Scope: §6.2 (`build/questions.md` §O P3-BC01-B1). Text only; section numbers unchanged.

- **§6.2 item 2 (P3-BC01-B1, human; architect review BC-01 B-1):** new named multi-aggregate exception "BC-01: one `UserAccount` and its own records (`OtpChallenge`, `UserSession`, `MfaEnrollmentTicket`, `AccessLogEntry`) in one transaction", bound: one user account. The account is the consistency boundary (INV-BC01-04, INV-BC01-17); no code change.

### Revision log (2026-12-03, wave 1 decisions)

Scope: §1.3, §5.5, §6.2, §7.3, §9.1 (`build/questions.md` §O). Text only; section numbers unchanged.

- **§6.2 item 2 (Q-BC03-PL-07, human):** new named multi-aggregate exception "BC-03 seeker document purge on #8", bound: all documents of one seeker.
- **§1.3, §7.3 (Q-BC03-PL-03/04, human):** Tesseract `ara+eng` OCR (`TikaTesseractExtractionEngine`, fallback `tika`) and an S3 `DocumentStore` adapter (AWS SDK v2, tested against MinIO) are in Phase 1; the runtime default stays `LocalFileDocumentStore`.
- **§9.1 (P3-HTTP-STATUS):** a module may map specific codes to statuses with no `ErrorKind` (410, 413, 422) in its own controller advice, keeping problem+json and `code`; no kernel change.
- **§9.1 (Q-BC01-P01):** an UNAUTHENTICATED refiner failure keeps its non-blank module code; otherwise `COMMON_UNAUTHENTICATED`.
- **§5.5 (Q-BC01-P02):** schedulers may run a top-level send under a given `MessageContext` (new K-48).

### Revision log (2026-12-03, G2 errata)

Scope of this errata: §2.3, §6.3 item 8 and §6.5 (`build/questions.md` §N).

- **§6.5 item 7 (CX-07):** adding a constant to an enum used in an event payload is a **breaking** change and needs a new `<Event>V2`; additive-only covers fields, not enum constants. String-typed status fields are not affected.
- **§6.5 item 6 (CX-13):** version-1 baseline list completed with #10 `detectedLanguage`, `taxonomyVersion`; #11 `parsedResumeId`; #20 `activatedAt`; #29 flat `criteria` (CX-08).
- **§6.5 item 8 (CX-02, CX-03):** a single-component value-object record whose component is `long` (kernel `TaxonomyVersion`) is a JSON **number** on the wire; `TaxonomyVersion` is the one type for taxonomy versions in all contracts.
- **§2.3 (CX-01, CX-04, CX-10, Q-SAGA-04, Saga Catalog F-2):** `AccountType` lives in `identityaccess.contracts.events`; BC-07/BC-09 read the new BC-02 list `LANGUAGE_LEVEL`; BC-09 consumes #48; BC-13 consumes #9 and #48; BC-04 consumes its own #8 and #53.
- **§6.3 item 8 (Q-SAGA-02, Q-SAGA-02-impl; added at the coordinator's request):** dead-letter list/replay enabled in all profiles with ADMIN + MFA; production uses a separate management port (`MANAGEMENT_PORT`, default 8081) and startup fails outside `local`/`docker`/`it` if it is not separate; `local`/`docker` keep actuator on the app port; every replay is logged with the admin ID. Appendix C-7 closed.

### Revision log (2026-11-30, G0 decisions)

- **R3 amended** (XR-02, G-XQ-02): contracts may also use `buildingblocks.domain.{Result, Error, ErrorKind}`; `Error` keeps its three fields `code`, `message`, `kind` (§4, §5.3).
- **Kernel identity** (XR-03, G-XQ-03, G-XQ-12): `UserAccountId`, `Role`, `Actor`, `ActorType`, `CurrentUser` now live in `org.jobsite.buildingblocks.sharedkernel` (moved from `buildingblocks.application`); identity equalities `JobSeekerId.value = UserAccountId.value`, `AdminId.value = UserAccountId.value`, `EmployerId` separate; new K-07 (§3.7, §5.2, §5.5, §8.2).
- **`SeekerDataPurged` #46** (XR-01, G-XQ-01): defined once in BC-04 `contracts.events` with `enum PurgeContext`; new R25 forbids copies of kernel and shared records (§2.3, §4, §6.2).
- **Schema.org Published Language** (XR-04, G-XQ-04): `CanonicalJobPosting`, `CanonicalLocation` in `buildingblocks.sharedkernel.schemaorg` (new §5.2.1, K-08); BC-07 exposes `JobPostingSchemaCompliance`; FND-Q05 text updated.
- **`Page<T>`** in `buildingblocks.contracts` (XR-30, K-32) (§5.4).
- **K-47** nested cross-module `send` = REQUIRES_NEW, nested `ask` = read-only join (XR-29, G-XQ-20) (§5.5, §5.9).
- **§6.2** named multi-aggregate exceptions (XR-37, G-XQ-19); payloads never carry free text extracted from user documents (XR-05, G-XQ-05); retention defaults (G-XQ-16).
- **§6.5** versioning decided: **additive-only** (Q-PROC-01, §H); G-XQ-08 extra fields are version 1. No longer BLOCKING.
- **§7.2** system-setting key prefix = module folder (XR-26, G-XQ-15); retention and upload properties (G-XQ-16, G-XQ-21).
- **§7.3** Translator stub unchanged; Content = external headless CMS read through `ContentReader` (XR-34, G-XQ-22); `IdentityMessageSender` (G-XQ-43); upload policy single source in BC-03 (XR-33, G-XQ-21); notification channel policy (Q-DOM-04, §H).
- **§8** MFA = TOTP for the four administrative roles, stub header `mfa=true` (G-XQ-14); account creation and `PARTNER` role (G-XQ-13); deletion grace period (G-EV-06); purge policy (G-XQ-17, MoL/PEF to confirm).
- **§2.3** refreshed (XR-45): new events #48–#53 (G-EV-01…06), EM re-sync subscribers (#22 → MR, #39 → IAM + CVA), sync calls (G-XQ-06, G-XQ-10). US-61 deferred (G-EV-07).
- **Appendix A**: every FND-Q has a Resolution line; FND-Q01 and FND-Q15 resolved; FND-Q09 superseded by G-EV-06. **Appendix C** added.

Normative words: **MUST** / **MUST NOT** are checked by a gate or a reviewer; **SHOULD** is a default a package may override with a reason.

---

## §1 Target Stack (decided)

Decided at G0 preflight on 2026-11-28 (`build/questions.md` §F, Q-STACK-01…11). Changing any row needs a human decision.

### §1.1 Platform

| Concern | Decision |
|---|---|
| Language | **Java 21** (LTS), Gradle toolchain `JavaLanguageVersion.of(21)` |
| Framework | **Spring Boot 3.x, latest stable 3.x release** (do not move to 4.x without a human decision) |
| Build | **Gradle, Kotlin DSL**, multi-project; version catalog `gradle/libs.versions.toml`; convention plugins in an included build `build-logic/` |
| Database | **PostgreSQL** (latest stable, image `postgres:16-alpine` or newer), **one schema per module**, no cross-schema foreign keys (§6.4) |
| Migrations | **Flyway**, one Flyway run per module schema (§7.4) |
| Persistence | Spring Data JPA (Hibernate 6) for aggregates, with separate JPA entity classes in `infrastructure.persistence`; `JdbcClient` for outbox/inbox |
| Messaging | **In-process transactional outbox relay + inbox** (§6). A broker (Kafka/RabbitMQ) can replace the transport later behind the `MessageTransport` port without changing modules |
| Search | **OpenSearch** (BC-12 Job Discovery only), via a thin `java.net.http` + Jackson REST client (`OpenSearchHttp`, BC-12 infrastructure; no vendor client library) |
| Architecture tests | **ArchUnit** (JUnit 5) in `tests/architecture` |
| Unit/acceptance tests | **JUnit 5** + AssertJ |
| Integration tests | **Testcontainers PostgreSQL** (+ OpenSearch container for BC-12) |
| Coverage | **JaCoCo**, line coverage **≥ 85 %** on `domain` + `application` per module |
| Mutation | **PIT** (pitest), mutation score **≥ 70 %** on `domain` + `application`; **≥ 80 %** for BC-09 `cv-job-analysis` and BC-11 `matching` |
| Formatting / lint | Spotless with google-java-format; Error Prone on `compileJava` |
| API docs | springdoc-openapi (OpenAPI 3) generated from `api` controllers |
| Base package | **`org.jobsite`** |

### §1.2 Gradle project layout

Every layer folder is one Gradle subproject. Because 15 subprojects would otherwise all be called `domain` (and their jars would collide inside the Spring Boot fat jar), `settings.gradle.kts` gives each a **unique project name** and sets `projectDir` explicitly.

| Folder | Gradle project name | Convention plugin |
|---|---|---|
| `src/building-blocks/kernel` | `:building-blocks-kernel` | `jobsite.kernel` (JDK only) |
| `src/building-blocks/application` | `:building-blocks-application` | `jobsite.kernel` (JDK only) |
| `src/building-blocks/infrastructure` | `:building-blocks-infrastructure` | `jobsite.infrastructure` |
| `src/building-blocks/testing` | `:building-blocks-testing` | `jobsite.test-fixtures` |
| `src/modules/<m>/domain` | `:<m>-domain` (e.g. `:job-posting-domain`) | `jobsite.domain` |
| `src/modules/<m>/application` | `:<m>-application` | `jobsite.application` |
| `src/modules/<m>/infrastructure` | `:<m>-infrastructure` | `jobsite.infrastructure` |
| `src/modules/<m>/api` | `:<m>-api` | `jobsite.api` |
| `src/modules/<m>/contracts` | `:<m>-contracts` | `jobsite.contracts` |
| `src/host` | `:host` | `jobsite.spring-boot-app` |
| `tests/kernel` | `:tests-kernel` | `jobsite.locked-tests` |
| `tests/architecture` | `:tests-architecture` | `jobsite.locked-tests` |
| `tests/modules/<m>/acceptance` | `:tests-<m>-acceptance` | `jobsite.locked-tests` |
| `tests/modules/<m>/integration` | `:tests-<m>-integration` | `jobsite.locked-tests` + Testcontainers |
| `tests/system` | `:tests-system` | `jobsite.locked-tests` + Testcontainers |

Each subproject uses the standard `src/main/java`, `src/main/resources`, `src/test/java` layout below its folder (e.g. `src/modules/job-posting/domain/src/main/java/org/jobsite/jobposting/domain/...`, `tests/modules/job-posting/acceptance/src/test/java/...`). The existing single folder `src/building-blocks/src` is replaced by the four subprojects above in step 1.1.

Allowed **Gradle** project dependencies (the convention plugins only add these; ArchUnit §4 re-checks at class level):

| Project | May depend on (project) |
|---|---|
| `building-blocks-kernel` | nothing |
| `building-blocks-application` | `building-blocks-kernel` |
| `building-blocks-infrastructure` | `building-blocks-kernel`, `building-blocks-application` |
| `<m>-contracts` | `building-blocks-kernel` |
| `<m>-domain` | `building-blocks-kernel` |
| `<m>-application` | `<m>-domain`, `<m>-contracts`, `building-blocks-kernel`, `building-blocks-application`, other modules' `-contracts` |
| `<m>-infrastructure` | `<m>-application`, `<m>-domain`, `<m>-contracts`, `building-blocks-*` (not `-testing`), other modules' `-contracts` |
| `<m>-api` | `<m>-application`, `<m>-domain`, `<m>-contracts`, `building-blocks-*` (not `-testing`) |
| `host` | everything under `src/` |
| `tests-*` | anything under `src/`, `building-blocks-testing` |

### §1.3 Version catalog (`gradle/libs.versions.toml`)

All versions are "latest stable" at the time step 1.1 runs; Spring-managed artifacts take their version from the Spring Boot BOM (imported as `platform(libs.spring.boot.bom)`; the `io.spring.dependency-management` plugin is **not** used).

**Plugins**

| Alias | Plugin id |
|---|---|
| `spring-boot` | `org.springframework.boot` |
| `spotless` | `com.diffplug.spotless` |
| `errorprone` | `net.ltgt.errorprone` |
| `pitest` | `info.solidsoft.pitest` |
| *(core)* | `jacoco`, `java-library`, `java-test-fixtures`, `jacoco-report-aggregation` |

**Libraries**

| Alias | Coordinates | Used in |
|---|---|---|
| `spring-boot-bom` | `org.springframework.boot:spring-boot-dependencies` | all (platform) |
| `spring-boot-starter-web` | `org.springframework.boot:spring-boot-starter-web` | api, host |
| `spring-boot-starter-validation` | `org.springframework.boot:spring-boot-starter-validation` | api |
| `spring-boot-starter-security` | `org.springframework.boot:spring-boot-starter-security` | api, building-blocks-infrastructure |
| `spring-boot-starter-oauth2-resource-server` | `org.springframework.boot:spring-boot-starter-oauth2-resource-server` | building-blocks-infrastructure (OIDC mode) |
| `spring-boot-starter-actuator` | `org.springframework.boot:spring-boot-starter-actuator` | host |
| `spring-boot-starter-data-jpa` | `org.springframework.boot:spring-boot-starter-data-jpa` | infrastructure |
| `spring-boot-starter-jdbc` | `org.springframework.boot:spring-boot-starter-jdbc` | building-blocks-infrastructure |
| `spring-boot-starter-json` | `org.springframework.boot:spring-boot-starter-json` | building-blocks-infrastructure |
| `jackson-datatype-jsr310` | `com.fasterxml.jackson.datatype:jackson-datatype-jsr310` | building-blocks-infrastructure |
| `flyway-core` | `org.flywaydb:flyway-core` | infrastructure |
| `flyway-postgresql` | `org.flywaydb:flyway-database-postgresql` | infrastructure |
| `postgresql` | `org.postgresql:postgresql` (runtime) | infrastructure, host |
| `springdoc-openapi` | `org.springdoc:springdoc-openapi-starter-webmvc-ui` | host |
| `tika-core` / `tika-parsers` | `org.apache.tika:tika-core`, `org.apache.tika:tika-parsers-standard-package` | document-language-infrastructure (`TextExtractor` adapter) |
| `commons-csv` | `org.apache.commons:commons-csv` | partner-integration-infrastructure (`PartnerJobFeed` CSV adapter, Q-DOM-02) |
| *(OCR, no Java artifact)* | Tesseract with `ara` + `eng` language data, installed as OS packages in the runtime image; driven through Tika's `TesseractOCRParser` (in `tika-parsers`) | document-language-infrastructure (`TikaTesseractExtractionEngine`, Q-BC03-PL-03/04) |
| `aws-sdk-bom` / `aws-s3` | `software.amazon.awssdk:bom` (platform), `software.amazon.awssdk:s3` | document-language-infrastructure (S3 `DocumentStore` adapter, Q-BC03-PL-03/04) |
| `testcontainers-minio` | `org.testcontainers:minio` | tests-document-language-integration (S3 adapter against MinIO) |
| `spring-boot-starter-test` | `org.springframework.boot:spring-boot-starter-test` | tests-*, builder unit tests in infrastructure/api |
| `spring-security-test` | `org.springframework.security:spring-security-test` | tests-* (integration) |
| `spring-boot-testcontainers` | `org.springframework.boot:spring-boot-testcontainers` | tests-*-integration, tests-system |
| `testcontainers-bom` | `org.testcontainers:testcontainers-bom` | tests (platform) |
| `testcontainers-junit` | `org.testcontainers:junit-jupiter` | tests-*-integration, tests-system |
| `testcontainers-postgresql` | `org.testcontainers:postgresql` | tests-*-integration, tests-system |
| `opensearch-testcontainers` | `org.opensearch:opensearch-testcontainers` | tests-job-discovery-integration |
| `junit-bom` | `org.junit:junit-bom` | all tests (platform) |
| `junit-jupiter` | `org.junit.jupiter:junit-jupiter` | all tests |
| `junit-platform-launcher` | `org.junit.platform:junit-platform-launcher` (runtime) | all tests |
| `assertj` | `org.assertj:assertj-core` | all tests |
| `archunit` | `com.tngtech.archunit:archunit-junit5` | tests-architecture |
| `awaitility` | `org.awaitility:awaitility` | tests-*-integration, tests-system (async outbox/inbox) |
| `mockito` | via `spring-boot-starter-test` | **builder unit tests only** (§10.4) |
| `pitest-junit5` | `org.pitest:pitest-junit5-plugin` | PIT runs |
| `errorprone-core` | `com.google.errorprone:error_prone_core` | all (errorprone config) |
| `google-java-format` | `com.google.googlejavaformat:google-java-format` | Spotless |

Not used on purpose: Lombok (records instead), MapStruct (hand-written mappers), Spring Modulith (ArchUnit chosen), Keycloak admin client (stub adapter in Phase 1, §7.3), MinIO SDK (the S3 adapter uses AWS SDK v2 only; MinIO is a test/local S3 server, Q-BC03-PL-03/04), any headless-CMS SDK (the BC-06 `ContentReader` HTTP adapter uses Spring's `RestClient`, §7.3).

---

## §2 Module catalog

### §2.1 Modules

Source: `build/state.json` → `modules`, `BUILD_ORCHESTRATOR.md` §7.1. Schema name per §3.6.

| BC | Name | Folder | Java package | DB schema | Type | Wave | TD § |
|---|---|---|---|---|---|---|---|
| BC-01 | Identity & Access | `identity-access` | `org.jobsite.identityaccess` | `identity_access` | Generic | 1 | §15 |
| BC-02 | Skills & Occupation Taxonomy | `taxonomy` | `org.jobsite.taxonomy` | `taxonomy` | Supporting | 1 | §11 |
| BC-03 | Document & Language Services | `document-language` | `org.jobsite.documentlanguage` | `document_language` | Generic | 1 | §15 |
| BC-04 | Job Seeker Profile | `job-seeker-profile` | `org.jobsite.jobseekerprofile` | `job_seeker_profile` | Supporting | 2 | §6 |
| BC-05 | Employer (incl. Verification) | `employer` | `org.jobsite.employer` | `employer` | Supporting | 2 | §7 |
| BC-06 | Content | `content` | `org.jobsite.content` | `content` | Generic | 2 | §15 |
| BC-07 | Job Posting & Management | `job-posting` | `org.jobsite.jobposting` | `job_posting` | Supporting | 3 | §8 |
| BC-08 | Partner Integration | `partner-integration` | `org.jobsite.partnerintegration` | `partner_integration` | Supporting (ACL) | 3 | §10 |
| BC-09 | CV & Job Posting Analysis | `cv-job-analysis` | `org.jobsite.cvjobanalysis` | `cv_job_analysis` | **Core** | 4 | §4 |
| BC-10 | Activity & Behavior Tracking | `activity-tracking` | `org.jobsite.activitytracking` | `activity_tracking` | Supporting | 4 | §12 |
| BC-11 | Matching & Recommendation | `matching` | `org.jobsite.matching` | `matching` | **Core** | 5 | §5 |
| BC-12 | Job Discovery | `job-discovery` | `org.jobsite.jobdiscovery` | `job_discovery` | Supporting | 6 | §9 |
| BC-13 | Application Tracking | `application-tracking` | `org.jobsite.applicationtracking` | `application_tracking` | Supporting (in scope, Q-SCOPE-01) | 6 | §14 |
| BC-14 | Back-Office & Moderation | `back-office` | `org.jobsite.backoffice` | `back_office` | Supporting | 7 | §13 |
| BC-15 | Notification | `notification` | `org.jobsite.notification` | `notification` | Generic | 7 | §15 |

Wave 0 = shared kernel (Phase 1) + `contracts` of all 15 modules (Phase 2).

### §2.2 Allowed dependency direction between modules

1. A module MAY depend on another module **only through that module's `contracts` subproject** (`org.jobsite.<other>.contracts..`). Never on its `domain`, `application`, `infrastructure` or `api`. (ArchUnit R9.)
2. Within the consuming module:
   - `org.jobsite.<other>.contracts.events..` MAY be used in the consumer's `application.subscriber` / `application.process` (event handlers, process managers) and in `infrastructure`.
   - `org.jobsite.<other>.contracts.api..` (synchronous public API) MAY be used **only in the consumer's `infrastructure.adapter`**, which implements a port the consumer owns in `domain.port` (TD §1 "Port (ACL)"). The consumer's domain never sees another module's types.
   - The consumer's `domain` MUST NOT depend on any other module's contracts.
3. Contracts projects never depend on each other, so mutual dependencies at module level (the cycles of `BUILD_ORCHESTRATOR.md` §7.2) never create a Gradle project cycle.
4. Upstream modules not yet built are replaced in the host by **stubs implementing their `contracts.api` interfaces** (`src/host/src/main/java/org/jobsite/host/stubs/`), owned by `integration-engineer`.

### §2.3 Expected contract usage (derived, informative)

Derived from EM §2/§3 subscriber columns (re-synced 2026-11-30, #1–#53), EM §6 synchronous calls (incl. the G-XQ-06 read-through calls), the TD ports and the new provider APIs of G-XQ-10. **The module package §9 is authoritative**; ArchUnit enforces only rule §2.2, not this table. `SystemSettingChanged` (#39) is consumed in Phase 1 by IAM (`identity-access.*`) and CVA (`cv-job-analysis.low-confidence-threshold`) only; BC-10 and BC-15 read application properties (G-XQ-15).

| Module | Uses contracts of (events # / API) |
|---|---|
| BC-01 identity-access | job-seeker-profile (#8; publishes the BC-04 #46 record, `PurgeContext.IAM`), back-office (#39). Provides `AccountType` in `identityaccess.contracts.events` (#45 payload; CX-01) |
| BC-02 taxonomy | — |
| BC-03 document-language | job-seeker-profile (#8; #46 record, `PurgeContext.DLS`) |
| BC-04 job-seeker-profile | identity-access (#45 incl. `AccountType` from `contracts.events`; `IdentityProvider` `createUserAccount`, `deleteUnactivatedAccount`), taxonomy (#36, `TaxonomyReader`), document-language (`DocumentStore`, `uploadPolicy`), cv-job-analysis (#10, #11, `ParsedResumeReader`); receives #46 from the 7 contexts (own record); consumes its own #8 (start) and #53 (mark deleted) (Saga Catalog F-2, F-3) |
| BC-05 employer | identity-access (#45 incl. `AccountType` from `contracts.events`, CX-01; `IdentityProvider` `createUserAccount`, `deleteUnactivatedAccount`, `grantEmployerRole`, `revokeEmployerRole`), document-language (`DocumentStore`, `uploadPolicy`), taxonomy (`TaxonomyReader`, list keys `INDUSTRY`, `COMPANY_SIZE`) |
| BC-06 content | — (reads the external headless CMS through its own `ContentReader` port, §7.3) |
| BC-07 job-posting | employer (#21d, `EmployerMembershipReader`, `EmployerPublicProfileReader`), partner-integration (#35), taxonomy (#36, `TaxonomyReader`, list keys `EDUCATION_LEVEL`, `GOVERNORATE`, `LOCALITY`, `LANGUAGE_LEVEL` (CX-04)) |
| BC-08 partner-integration | job-posting (`JobPostingSchemaCompliance`), content (`ContentQueries.findArticleUrl`) |
| BC-09 cv-job-analysis | job-seeker-profile (#3, #4, #5, #8, #48 (CX-10), `SeekerProfileReader` incl. `findParseDecisions`; #46 record, `PurgeContext.CVA`), job-posting (#22, #23, `JobPostingReader`), taxonomy (#36, `TaxonomyReader`), document-language (`TextExtractor`, `Translator`), back-office (#39) |
| BC-10 activity-tracking | job-seeker-profile (#1, #2, #8, #47, #48; #46 record, `PurgeContext.ACT`), identity-access `AccountType` (#45, `contracts.events`, CX-01), matching (#14, #15, #17, #52), employer (#19), job-posting (#22), job-discovery (#29–#32), partner-integration (#34), application-tracking (#40–#42), identity-access (#43, #45) |
| BC-11 matching | job-seeker-profile (#6, #7, #8, #9, #47, #48; #46 record, `PurgeContext.MR`), cv-job-analysis (#12, #13, `MatchingProfileReader`), employer (#21d, #51, `EmployerMembershipReader`), job-posting (#22, #25–#28), activity-tracking (#37), application-tracking (#40, #42), taxonomy (`TaxonomyReader`) |
| BC-12 job-discovery | job-seeker-profile (#7 no-op, #8, #9, #48; #46 record, `PurgeContext.JD`), employer (#21a, #21c, #50, `EmployerPublicProfileReader`), job-posting (#22–#28, `JobPostingReader`), taxonomy (#36, `TaxonomyReader`), matching (`RankedResultsReader`), cv-job-analysis (`QueryUnderstanding`), document-language (`DocumentStore.publicUrl`), content (`ContentQueries.featuredJobPostingIds`) |
| BC-13 application-tracking | job-seeker-profile (#8, #9, #48 (Q-SAGA-04), `SeekerProfileReader`; #46 record, `PurgeContext.APP`), job-posting (#26, #28, `JobPostingReader`), employer (`EmployerMembershipReader`, `EmployerPublicProfileReader`), document-language (`DocumentStore.signedUrl`) |
| BC-14 back-office | employer (#21a, #21b, `EmployerAdminCommands`, `VerificationOfficerCommands` incl. revoke / return-to-manual-review, `EmployerAdminReader`, `EmployerVerificationReader`, `EmployerMembershipReader.memberUserAccountIds`), matching (#18, `MatchingPolicyAdminApi`), partner-integration (#34, `PartnerAdministrationApi`, `PartnerDirectoryReader`), job-seeker-profile (`JobSeekerAdminCommands`, `JobSeekerAdminReader`), job-posting (`JobPostingModerationApi`, `JobPostingReader`, `JobPostingAdminReader`), taxonomy (`TaxonomyAdministration`), identity-access (`IdentityAdministration`, the `@StaffOnly` admin interface split from `IdentityProvider` in Phase 5), activity-tracking (`ActivityReportReader`, `PurgeRunReader`) |
| BC-15 notification | identity-access (#43, `ContactLookup`), job-seeker-profile (#1, #2, #8, #9, #48, #53), cv-job-analysis (#10, #11), matching (#14, #15, #16), employer (#19, #21a, #21b, #21d, #49, #50, #51, `EmployerMembershipReader.memberUserAccountIds`), job-posting (#24 ack only, #26, #28, `JobPostingReader`), job-discovery (#33), application-tracking (#40, #41, `ApplicationReader`) |

`SeekerDataPurged` (#46) is published by 7 modules (CVA, MR, JD, ACT, APP, IAM, DLS). Its record and `enum PurgeContext {CVA, MR, JD, ACT, APP, IAM, DLS}` are defined **once**, in `org.jobsite.jobseekerprofile.contracts.events` (G-XQ-01); every purging module already depends on `job-seeker-profile` contracts through #8, imports the record and keeps no copy (R16, R25).

New events of 2026-11-30 (G-EV-01…06): #48 `JobSeekerReactivated` (BC-04 → MR, JD, NTF, ACT; since G2 also CVA (CX-10) and APP (Q-SAGA-04)), #49 `EmployerVerificationRejected` (BC-05 → NTF), #50 `EmployerVerificationRevoked` (BC-05 → JD, NTF), #51 `EmployerReactivated` (BC-05 → MR, NTF), #52 `CandidateSearchPerformed` (BC-11 → ACT), #53 `AccountDeletionCompleted` (BC-04 → NTF, and BC-04 itself, Saga F-2). No login/session event exists; US-61 is deferred (G-EV-07).

G2 subscriber changes for the post-G2 Event Map sync: #9 `JobSeekerDeactivated` gains APP (Q-SAGA-04); #48 gains CVA (CX-10) and APP (Q-SAGA-04); #53 gains JSP (self-subscription). Every purging module except IAM, DLS and NTF (i.e. CVA, MR, JD, APP, and ACT as before) keeps a `purged_seeker` tombstone and ignores later seeker-keyed events (Saga Catalog §2.5); this needs no contract change.

---

## §3 Naming conventions

These match `build/design/packages/_PACKAGE_TEMPLATE.md` exactly. Packages MUST NOT deviate.

### §3.1 Java packages

| Item | Rule | Example |
|---|---|---|
| Module root | `org.jobsite.<pkg>`, `<pkg>` = folder without dashes | `job-posting` → `org.jobsite.jobposting` |
| Layers | `org.jobsite.<pkg>.{domain,application,infrastructure,api,contracts}` | `org.jobsite.jobposting.domain` |
| Domain sub-packages | `domain.{model,event,service,policy,repository,port}` (TD §18) | `org.jobsite.jobposting.domain.model.JobPosting` |
| Application sub-packages | `application.{command,query,subscriber,process}` | `org.jobsite.jobposting.application.command.PublishJobPostingHandler` |
| Infrastructure sub-packages | `infrastructure.{persistence,messaging,adapter,config}` | `org.jobsite.jobposting.infrastructure.persistence.JobPostingJpaEntity` |
| API | `api` (controllers), `api.dto` (request/response records) | `org.jobsite.jobposting.api.JobPostingController` |
| Contracts | `contracts.events` (integration event records), `contracts.api` (public API interfaces + DTO records) | `org.jobsite.jobposting.contracts.events.JobPublished` |
| Kernel | `org.jobsite.buildingblocks.{domain,sharedkernel,contracts,application,infrastructure,testing}` | `org.jobsite.buildingblocks.domain.AggregateRoot` |
| Host | `org.jobsite.host` | `org.jobsite.host.JobSiteApplication` |
| `<Pkg>` (PascalCase of folder) | used in fixed class names | `job-posting` → `JobPosting`, `cv-job-analysis` → `CvJobAnalysis` |

Fixed class names per module (used by the host, tests and other agents):

| Class | Layer | Purpose |
|---|---|---|
| `org.jobsite.<pkg>.application.<Pkg>Dependencies` | application | record of everything the module's handlers need (repositories, ports, `Clock`, `IdGenerator`, `EventPublisher`) |
| `org.jobsite.<pkg>.application.<Pkg>ApplicationModule` | application | `public static HandlerSet handlers(<Pkg>Dependencies deps)` — the single place handlers are constructed (§5.6) |
| `org.jobsite.<pkg>.infrastructure.config.<Pkg>ModuleConfiguration` | infrastructure | Spring `@Configuration`: builds `<Pkg>Dependencies` from adapters, registers the `HandlerSet`, declares `ModuleDescriptor`, JPA repositories, Flyway location |
| `org.jobsite.<pkg>.api.<Pkg>ApiConfiguration` | api | Spring `@Configuration` importing the module's controllers |
| `org.jobsite.<pkg>.infrastructure.config.<Pkg>Module` | infrastructure | `public static final ModuleId ID = new ModuleId("<folder>")` |

### §3.2 Types

| Item | Rule | Example |
|---|---|---|
| Value object | Java `record` implementing `ValueObject` (enums allowed for closed sets) | `record SalaryRange(BigDecimal min, BigDecimal max, Currency currency) implements ValueObject` |
| Typed ID | `record <Name>Id(UUID value) implements TypedId`; non-null; `static <Name>Id newId(IdGenerator ids)`; `static <Name>Id of(String)` | `record JobPostingId(UUID value) implements TypedId` |
| Composite / code identity | record implementing `Identifier` | `record MatchId(JobSeekerId jobSeekerId, JobPostingId jobPostingId) implements Identifier`; `SkillCode` |
| Aggregate root | class extending `AggregateRoot<ID>`; name = TD name | `JobPosting extends AggregateRoot<JobPostingId>` |
| Domain event | record implementing `DomainEvent`, in `domain.event`, past tense | `record JobPostingPublished(...)` (internal) |
| Integration event | record implementing `IntegrationEvent`, annotated `@IntegrationEventType`, in `contracts.events`, **name = Event Map name** | `@IntegrationEventType(name = "JobPublished", version = 1, aggregateType = "JobPosting") record JobPublished(...)` |
| Command / query | record implementing `Command<R>` / `Query<R>`, imperative / noun-phrase name from TD | `record PublishJobPosting(JobPostingId jobPostingId, Actor actor) implements Command<Void>` |
| Handler | `<CommandName>Handler`, `<QueryName>Handler`, `On<EventName>` for subscribers | `PublishJobPostingHandler`, `OnEmployerDeactivated` |
| Repository | `<Aggregate>Repository` interface in `domain.repository` (TD §17) | `JobPostingRepository` |
| Port | interface in `domain.port`, name from TD | `TaxonomyReader`, `GovernmentRegistry` |
| JPA entity | `<Aggregate>JpaEntity` (and `<Entity>JpaEntity`), `@Entity(name = "<Pkg><Aggregate>")` to keep JPA entity names unique | `@Entity(name = "JobPostingJobPosting")` |
| REST DTO | `<Name>Request`, `<Name>Response` records in `api.dto` | `PublishJobPostingRequest` |

### §3.3 Expected failures and error codes

- Expected failures (validation, not found, forbidden, invalid state, conflict) are returned as `Result.failure(Error)` (§5.3). **Exceptions are only for bugs** (null where forbidden, impossible state) and infrastructure faults.
- Error code format: `<MODULE>_<REASON>`, upper snake case; `MODULE` = folder in upper snake case. Regex: `^[A-Z][A-Z0-9]*(_[A-Z0-9]+)+$`.
  - Examples: `JOB_POSTING_INVALID_TRANSITION`, `EMPLOYER_REGISTRATION_NUMBER_TAKEN`, `CV_JOB_ANALYSIS_RESUME_NOT_FOUND`.
- Reserved prefix `COMMON_` for kernel and HTTP-layer codes (§9.2). Modules MUST NOT use `COMMON_`.
- Every error code a module can return is listed in its package §10/§12 with its HTTP status.

### §3.4 Time

- All timestamps are `java.time.Instant` in UTC; calendar dates without time (e.g. a deadline date if the package says so) are `LocalDate`. `java.util.Date`, `Calendar`, `LocalDateTime` and `ZonedDateTime` MUST NOT appear in domain, application or contracts.
- The current time comes from an injected `java.time.Clock` (bean `Clock.systemUTC()` in production, `MutableClock` from `building-blocks-testing` in tests). Aggregates receive `Instant now` as a method argument; only application handlers and domain services hold a `Clock`. `Instant.now()`, `System.currentTimeMillis()`, `LocalDate.now()` without a clock are forbidden in `domain` and `application` (R8).
- New UUIDs come from the injected `IdGenerator` (§5.1); `UUID.randomUUID()` is forbidden in `domain` and `application` (R8).
- PostgreSQL columns: `timestamptz`; Hibernate `hibernate.jdbc.time_zone=UTC`. JSON: ISO-8601 with `Z` (`2026-11-28T09:30:00Z`).

### §3.5 Database

| Item | Rule | Example |
|---|---|---|
| Schema | folder with dashes → underscores | `job_posting` |
| Tables, columns | `snake_case`; table name = aggregate/entity in snake case | `job_posting`, `job_posting_skill_requirement` |
| PK | `id uuid` (or the TD identity, e.g. `job_seeker_id`) | |
| Optimistic lock | `version bigint not null` on every aggregate root table | |
| Kernel tables | every schema has `outbox` and `inbox` (§6.2, §6.3) | `job_posting.outbox` |
| Cross-schema | **no foreign keys, no joins, no views across schemas**; other modules referenced by ID columns only | `employer_id uuid not null` (no FK) |
| Flyway history | `<schema>.flyway_schema_history` | |

### §3.6 REST

- Base path `/api/v1/<resource-plural>` in kebab case (`/api/v1/job-postings`, `/api/v1/job-seekers/{jobSeekerId}/saved-searches`). Admin endpoints: `/api/v1/admin/<resource-plural>`.
- JSON camelCase; IDs as UUID strings; enums as upper-snake strings; `Instant` as ISO-8601 UTC; absent optional values are omitted or `null`, never guessed (TD §2 rule 10).
- Errors: RFC 7807 `application/problem+json` with extension members `code` (= error code) and `correlationId` (§9).
- Collections: `?page=0&size=20` (max `size` 100); response `{ "items": [...], "page": 0, "size": 20, "totalItems": 123 }`.
- Commands that create return `201 Created` + `Location`; other commands `200` with a body or `204`; queries `200`.
- Correlation: request header `X-Correlation-Id` (UUID) is accepted or generated and echoed in the response.

### §3.7 Security roles

Exactly these (enum `org.jobsite.buildingblocks.sharedkernel.Role`, §5.2; no module redefines it, R25): `GUEST`, `JOB_SEEKER`, `EMPLOYER_OWNER`, `EMPLOYER_RECRUITER`, `ADMIN`, `VERIFICATION_OFFICER`, `CONTENT_EDITOR`, `MATCHING_POLICY_OWNER`, `PARTNER`. Spring authority = `ROLE_<name>`.

### §3.8 Integration events

- `eventType` = Event Map name, past tense, exactly as in EM §2 (`JobPublished`, `SeekerDataPurged`). Docs cite the Event Map number (`JobPublished` #22).
- `aggregateType` = TD aggregate root name (`JobPosting`, `JobSeeker`, `Employer`, `VerificationRequest`).
- Envelope from TD §2.1 (§6.1). Payload = IDs + minimum fields only; **no personal data** (TD §2 rule 7, NFR-39; ArchUnit R18). Payloads **never carry free text extracted from user documents** (CV text, parsed field values): consumers read such values through the owner's reader API (e.g. `ResumeParsed` #10 carries IDs and counts only; BC-04 reads fields via BC-09 `ParsedResumeReader`; XR-05, G-XQ-05).
- ID fields in payloads use the shared-kernel typed IDs (§5.2) where one exists (`JobSeekerId`, `EmployerId`, `JobPostingId`, `PartnerId`, `AdminId`, `DocumentId`, `UserAccountId`), otherwise `UUID` (local IDs such as `resumeId`, `applicationId`, `savedSearchId`). On the wire every typed ID is a plain UUID string (G-XQ-44). The same identity has the same field name in every event: `userAccountId` in #43 and #45 (XR-49); #52 names its user-account field `searchedBy` by role.
- Event numbers run from #1 to **#53** (EM re-synced 2026-11-30). Examples for the newest: `JobSeekerReactivated` #48 (`aggregateType = "JobSeeker"`), `EmployerVerificationRejected` #49 (`"VerificationRequest"`, `aggregateId = employerId`), `EmployerVerificationRevoked` #50 and `EmployerReactivated` #51 (`"Employer"`), `CandidateSearchPerformed` #52 (`"CandidateSearch"`, `aggregateId = employerId`), `AccountDeletionCompleted` #53 (`"JobSeeker"`).

### §3.9 Test IDs

| Kind | ID | Where | Written by |
|---|---|---|---|
| Unit (domain) | `T-BCNN-U##` | `src/modules/<m>/{domain,application}/src/test/java` | builder (TDD) |
| Application / acceptance | `T-BCNN-A##` | `tests/modules/<m>/acceptance` | test-designer (locked) |
| Integration | `T-BCNN-I##` | `tests/modules/<m>/integration` | test-designer (locked) |
| Acceptance criterion | `AC-BCNN-##` | package §14.2 | planner |
| Kernel | `T-KRN-##` (behaviours `K-##` in §5/§6) | `tests/kernel` | test-designer (locked) |
| System / saga | `T-SYS-##` | `tests/system` | integration-engineer |

Each test method carries the IDs in `@DisplayName`, e.g. `@DisplayName("T-BC07-A03 AC-BC07-02 publishing a draft emits JobPublished")`, and the class carries `@Tag("BC-07")`. The trace matrix (`build/trace/BC-NN.md`) is built by grepping these.

---

## §4 Layering and dependency rules

Encoded as ArchUnit tests in `tests/architecture` (Phase 1.2), one test per rule, named `R##_<short_name>`. "Module" means any package `org.jobsite.<pkg>` other than `buildingblocks` and `host`. Rules apply to production classes only (test classes excluded via `ImportOption.DoNotIncludeTests`).

**Layer rules**

- **R1 — Domain is pure.** Classes in `org.jobsite.<pkg>.domain..` depend only on `java..`, `org.jobsite.<pkg>.domain..`, `org.jobsite.buildingblocks.domain..` and `org.jobsite.buildingblocks.sharedkernel..` (incl. `sharedkernel.schemaorg`, `Role`, `Actor`).
- **R2 — Application is framework-free.** Classes in `org.jobsite.<pkg>.application..` depend only on `java..`, `org.jobsite.<pkg>.{domain,application,contracts}..`, `org.jobsite.buildingblocks.{domain,sharedkernel,contracts,application}..` and `org.jobsite.<other>.contracts.events..`. In particular no `org.springframework..`, `jakarta..`, `com.fasterxml..`, `org.hibernate..` (see FND-Q08). Transactions are applied by the bus (§5.6).
- **R3 — Contracts depend on the JDK only (amended 2026-11-30, G-XQ-02).** Classes in `org.jobsite.<pkg>.contracts..` depend only on `java..`, `org.jobsite.buildingblocks.contracts..`, `org.jobsite.buildingblocks.sharedkernel..` (incl. `sharedkernel.schemaorg`) and **exactly these classes** of `org.jobsite.buildingblocks.domain`: `Result`, `Result$Success`, `Result$Failure`, `Error`, `ErrorKind` (all JDK-only, in `building-blocks-kernel`; FND-Q02). Any other `buildingblocks.domain` class (`Entity`, `AggregateRoot`, `DomainEvent`, `ValueObject`, …) is forbidden in contracts. The ArchUnit test implements this as an explicit allow-list. Contracts MUST NOT depend on their own module's domain, application, infrastructure or api, nor on another module's contracts (§2.2 rule 3). `contracts.api` commands return `Result<…>`; reads return `Optional`/DTO records, or `Result` when the provider has expected failures.
- **R4 — Dependency direction.** `domain` does not depend on `application`, `infrastructure` or `api`; `application` does not depend on `infrastructure` or `api`; `api` does not depend on `infrastructure`; `infrastructure` does not depend on `api`. (domain ← application ← infrastructure / api.)
- **R5 — No domain leak through the API.** Classes in `..api..` do not depend on classes that extend `Entity` or `AggregateRoot`; controllers call only `CommandBus` / `QueryBus` and map to `api.dto` records.
- **R6 — Persistence technology only in infrastructure.** Only `org.jobsite.<pkg>.infrastructure..`, `org.jobsite.buildingblocks.infrastructure..` and `org.jobsite.host..` may depend on `jakarta.persistence..`, `org.hibernate..`, `org.springframework.data..`, `org.springframework.jdbc..`, `org.springframework.orm..`, `org.flywaydb..`, `java.sql..`, `javax.sql..`.
- **R7 — No Spring in the domain.** No class in `..domain..` (module or kernel) or `..contracts..` is annotated with, or depends on, any `org.springframework..` or `jakarta..` type.
- **R8 — No ambient time or randomness.** Classes in `..domain..` and `..application..` do not call `Instant.now()`, `LocalDate.now()`, `LocalDateTime.now()`, `ZonedDateTime.now()`, `OffsetDateTime.now()`, `System.currentTimeMillis()`, `Clock.systemDefaultZone()`, `Clock.systemUTC()` or `UUID.randomUUID()`; and do not use `java.util.Date`, `java.util.Calendar`, `java.time.LocalDateTime`.

**Module boundary rules**

- **R9 — Contracts-only coupling.** A class in module A depends on module B (B ≠ A) only through `org.jobsite.B.contracts..`.
- **R10 — Where other modules' contracts may be used.** Dependencies on `org.jobsite.B.contracts.api..` come only from `org.jobsite.A.infrastructure..`; dependencies on `org.jobsite.B.contracts.events..` come only from `org.jobsite.A.application.{subscriber,process}..` and `org.jobsite.A.infrastructure..`. No class in `org.jobsite.A.domain..` depends on any `org.jobsite.B..`.
- **R11 — Host is the only composition root.** Only classes in `org.jobsite.host..` are annotated `@SpringBootApplication` or declare `public static void main(String[])`. `@Configuration` classes exist only in `..infrastructure..`, `..api..`, `org.jobsite.buildingblocks.infrastructure..` and `org.jobsite.host..`. Nothing in `src/` depends on `org.jobsite.host..` except the host itself.
- **R12 — Kernel does not know modules.** `org.jobsite.buildingblocks..` does not depend on any module package.
- **R13 — No package cycles** within a module (`slices().matching("org.jobsite.(*)..")` and per-layer sub-packages are free of cycles).

**Shape rules**

- **R14 — Value objects and events are records.** Every class implementing `ValueObject`, `DomainEvent` or `IntegrationEvent` is a `record` (or an `enum` for `ValueObject`).
- **R15 — Typed IDs.** Every class implementing `TypedId` is a record with exactly one component, `UUID value`.
- **R16 — Integration events are well-formed.** Every class in `..contracts.events..` that is a top-level record implements `IntegrationEvent` and is annotated `@IntegrationEventType`; the `name` values are unique across all modules. `SeekerDataPurged` is no exception: it is defined exactly once, in `org.jobsite.jobseekerprofile.contracts.events`, and its 7 publishers import it (G-XQ-01). Supporting records and enums used inside event payloads (e.g. `PurgeContext`, `TaxonomyChange`) may sit next to the events without the annotation.
- **R17 — Controllers.** `@RestController` classes exist only in `..api..`; every class-level `@RequestMapping` path starts with `/api/v1/`; every public handler method is annotated `@PreAuthorize` or `@PublicEndpoint` (kernel annotation for GUEST-accessible endpoints).
- **R18 — No personal data in events.** No record component of an `IntegrationEvent` (recursively) is named (case-insensitive) `name`, `firstName`, `lastName`, `fullName`, `email`, `emailAddress`, `phone`, `mobile`, `mobileNumber`, `address`, `nationalId`, `idNumber`, `dateOfBirth`, `birthDate`, `cvText`, `resumeText`, `password` (denylist, FND-Q13).
- **R19 — JPA mapping stays in its schema.** Every `@Entity` lives in `org.jobsite.<pkg>.infrastructure.persistence..` and carries `@Table(schema = "<schema of pkg>")` matching §2.1.
- **R20 — No field injection.** No field is annotated `@Autowired`, `@Inject` or `@Value`; constructor injection only.
- **R21 — Handlers return Result.** Every implementation of `CommandHandler`, `QueryHandler` and `IntegrationEventHandler` lives in `..application..` (or `org.jobsite.buildingblocks..` test fixtures).
- **R25 — Shared types are defined once (new 2026-11-30; XR-01, XR-03, XR-04, XR-30).** No class outside `org.jobsite.buildingblocks..` has the simple name `UserAccountId`, `Role`, `Actor`, `ActorType`, `CurrentUser`, `AuthenticatedUser`, `Page`, `CanonicalJobPosting` or `CanonicalLocation`; no class outside `org.jobsite.jobseekerprofile.contracts.events` has the simple name `SeekerDataPurged` or `PurgeContext`. Contracts packages other than `contracts.events` and `contracts.api` (e.g. `contracts.schema`, `contracts.event`) do not exist.

**Migration rules** (checked by a JUnit test in `tests/architecture` that scans files, not classes)

- **R22 — Migration location.** Module migrations live only in `src/modules/<m>/infrastructure/src/main/resources/db/migration/<schema>/` and are named `V<n>__<description>.sql` with `n ≥ 1`. Kernel migrations (outbox/inbox) live only in `src/building-blocks/infrastructure/src/main/resources/db/kernel/` and use `V0_<n>__…`.
- **R23 — No cross-schema references in SQL.** A module migration contains no schema-qualified identifier other than its own schema, no `REFERENCES <other_schema>.`, no `SET search_path` and no `CREATE SCHEMA`.
- **R24 — No cross-schema foreign keys at runtime.** Against a migrated Testcontainers database: `information_schema.table_constraints` + `constraint_column_usage` contain no `FOREIGN KEY` whose referenced table schema differs from the constraint's schema.

Each rule MUST have a deliberately broken sample (Phase 1.2 "a deliberately broken sample fails them"), kept under `tests/architecture/src/test/resources/violations/` or as ArchUnit tests over a fixture package `org.jobsite.archfixture..` that is excluded from the real check.

---

## §5 Shared kernel (`src/building-blocks`)

Public API and required behaviour. Behaviours are numbered `K-##`; Phase 1.3 writes one or more `T-KRN-##` tests per behaviour against the public API only. Signatures are the contract; private details are free.

### §5.1 Domain building blocks — `org.jobsite.buildingblocks.domain` (`building-blocks-kernel`, JDK only)

```java
public interface ValueObject {}                                    // marker
public interface Identifier extends ValueObject {}                 // any identity (typed, composite, code)
public interface TypedId extends Identifier { UUID value(); }      // UUID-backed identity

public interface IdGenerator { UUID newUuid(); }                   // RandomIdGenerator in infrastructure

public abstract class Entity<ID extends Identifier> {
  protected Entity(ID id);                 // K-01: null id -> NullPointerException
  public final ID id();
  @Override public final boolean equals(Object o);   // K-02: equal iff same concrete class and equal id
  @Override public final int hashCode();             // K-02: derived from id only
}

public abstract class AggregateRoot<ID extends Identifier> extends Entity<ID> {
  protected AggregateRoot(ID id);
  protected AggregateRoot(ID id, long version);      // for rehydration from persistence
  protected final void raise(DomainEvent event);     // K-03: null -> NPE; appended in call order
  public final List<DomainEvent> domainEvents();     // K-04: unmodifiable snapshot, raise order
  public final List<DomainEvent> pullDomainEvents(); // K-05: returns events in order and clears them
  public final long version();                       // K-06: 0 for new aggregates; set by rehydration
}

public interface DomainEvent { Instant occurredAt(); }
```

| ID | Behaviour |
|---|---|
| K-01 | `Entity` constructor rejects a `null` id with `NullPointerException`. |
| K-02 | Two entities are equal iff they have the same concrete class and equal ids; `hashCode` is consistent with that; an entity is never equal to a different class with the same id. |
| K-03 | `raise(null)` throws `NullPointerException`; raised events are kept in order. |
| K-04 | `domainEvents()` returns an unmodifiable list (mutation throws `UnsupportedOperationException`) and does not clear. |
| K-05 | `pullDomainEvents()` returns all raised events in order, and a second call returns an empty list. |
| K-06 | `version()` of a new aggregate is 0; the rehydration constructor sets it. Version is incremented by persistence, never by the domain. |

### §5.2 Shared-kernel value types — `org.jobsite.buildingblocks.sharedkernel` (`building-blocks-kernel`, JDK only)

From TD §3, plus `UserAccountId` and the security types `Role`, `Actor`, `ActorType`, `CurrentUser` (FND-Q03, G-XQ-03; moved here from `buildingblocks.application` so that `contracts.api` may use them under R3). No module redefines any of them (R25). Pattern for every VO built from outside input: **`static Result<T> of(...)` returns a failure** for invalid input; the canonical constructor validates the same rules and throws `IllegalArgumentException` (a bypass is a bug).

| Type | Declaration | Rules (K-##) |
|---|---|---|
| `JobSeekerId`, `EmployerId`, `JobPostingId`, `PartnerId`, `AdminId`, `DocumentId`, `UserAccountId` | `record X(UUID value) implements TypedId` with `static X newId(IdGenerator)`, `static Result<X> of(String)` | K-10: null value → NPE; `of("not-a-uuid")` → failure `COMMON_INVALID_ID`; opaque, never parsed for meaning; `toString()` returns the UUID string |
| Identity equalities (G-XQ-12) | `static JobSeekerId JobSeekerId.forUserAccount(UserAccountId id)`, `static AdminId AdminId.forUserAccount(UserAccountId id)` | K-07: IAM generates `UserAccountId`; `JobSeekerId.forUserAccount(u).value()` = `u.value()`; `AdminId.forUserAccount(u).value()` = `u.value()`; null → NPE. `EmployerId` is **separate** (generated by BC-05, linked to user accounts only through `EmployerMembership`, §8.3); there is no `EmployerId.forUserAccount` |
| `SkillCode`, `OccupationCode`, `TrainingProgramCode` | `record X(String value) implements Identifier`, `static Result<X> of(String)` | K-11 (decided, G-XQ-23): input is trimmed; then non-blank, ≤ 64 chars, matches `^[A-Za-z0-9][A-Za-z0-9._:/-]*$` (allows `/` for ESCO URIs and `.` for ISCO-08); else `COMMON_INVALID_TAXONOMY_CODE`; equality by exact (trimmed) value. BC-02 may tighten the format for codes it creates, never loosen it |
| `TaxonomyVersion` | `record TaxonomyVersion(long value) implements ValueObject, Comparable<TaxonomyVersion>` with `next()` | K-12: value ≥ 1; `next()` = value + 1; ordering by value (used in #36 payloads, G-XQ-44) |
| `Language` | `enum Language implements ValueObject { AR, EN }` with `static Result<Language> of(String)` | K-13: case-insensitive parse of `ar`/`en`; unknown → `COMMON_UNSUPPORTED_LANGUAGE` |
| `LocalizedText` | `record LocalizedText(String ar, String en) implements ValueObject` with `static Result<LocalizedText> of(String ar, String en)`, `String in(Language)` | K-14: both non-blank (reference data rule TD §3) else `COMMON_LOCALIZED_TEXT_INCOMPLETE`; `in(AR)` = `ar` |
| `Location` | `record Location(String governorateCode, String localityCode) implements ValueObject` (`localityCode` nullable) | K-15: governorate non-blank else `COMMON_INVALID_LOCATION`; locality optional and never defaulted; codes come from Taxonomy reference data (validity against the list is checked by the owning module, not the kernel) |
| `SalaryRange` | `record SalaryRange(BigDecimal min, BigDecimal max, Currency currency) implements ValueObject`; `static Result<SalaryRange> of(BigDecimal min, BigDecimal max, Currency currency)` | K-16: each bound nullable ("either bound may be empty"); non-null bounds ≥ 0; if both present `min ≤ max`; `currency` null → `ILS`; violations → `COMMON_INVALID_SALARY_RANGE` |
| `ExperienceRange` | `record ExperienceRange(Integer minYears, Integer maxYears) implements ValueObject` | K-17: bounds nullable, ≥ 0, `min ≤ max` else `COMMON_INVALID_EXPERIENCE_RANGE` |
| `EducationLevel` | `record EducationLevel(String code, int rank) implements ValueObject, Comparable<EducationLevel>` with `boolean isAtLeast(EducationLevel other)` | K-18: code non-blank, rank ≥ 0; `isAtLeast` compares rank (ordered reference data, TD §3) |
| `WorkArrangement` | `enum { PHYSICAL, ONLINE, HYBRID }` | K-19: closed set |
| `ContractType` | `enum { FULL_TIME, PART_TIME, TRAINING, PROJECT_BASED }` | K-19: closed set |

Security types (same package, JDK only; behaviour K-45):

```java
public enum Role { GUEST, JOB_SEEKER, EMPLOYER_OWNER, EMPLOYER_RECRUITER, ADMIN,
                   VERIFICATION_OFFICER, CONTENT_EDITOR, MATCHING_POLICY_OWNER, PARTNER;
                   public boolean isAdministrative(); }  // ADMIN, VERIFICATION_OFFICER, CONTENT_EDITOR, MATCHING_POLICY_OWNER
public record Actor(UserAccountId userAccountId /* null for GUEST/SYSTEM */, Set<Role> roles,
                    boolean mfaVerified, ActorType type) {
  public static Actor guest();
  public static Actor system();                    // event handlers, scheduled jobs
  public boolean hasRole(Role role);
  public boolean hasAnyRole(Role... roles);
}
public enum ActorType { USER, GUEST, SYSTEM }
public interface CurrentUser { Actor actor(); }     // implemented in building-blocks-infrastructure over Spring Security (§5.8, §8.2)
```

Not in the kernel on purpose (TD §3 note): `JobSeeker`, `Employer`, `JobPosting` models.

### §5.2.1 Schema.org Published Language — `org.jobsite.buildingblocks.sharedkernel.schemaorg` (`building-blocks-kernel`, JDK only)

Pure data records that mirror the external, stable Schema.org `JobPosting` standard (G-XQ-04, XR-04). They are shared like ESCO codes: BC-08 translates partner rows **to** `CanonicalJobPosting` and carries it in `JobImportedFromPartner` (#35); BC-07 maps its aggregate to it and owns the compliance rules. Shape taken from the BC-07 draft (§9.3) unchanged:

```java
public record CanonicalJobPosting(
    String title, String description, Language inLanguage,
    LocalDate datePosted, LocalDate validThrough,
    List<String> employmentType,          // Schema.org values; ContractType mapping G-XQ-38
    String hiringOrganizationName,        // nullable for employer source (resolved at render time)
    CanonicalLocation jobLocation,        // nullable when jobLocationType = "TELECOMMUTE"
    String jobLocationType,               // null or "TELECOMMUTE"
    String occupationalCategory,          // OccupationCode value, nullable for partner source
    List<String> skills,                  // SkillCode values
    String educationRequirements,         // EducationLevel code, nullable
    Integer experienceMinYears, Integer experienceMaxYears,
    BigDecimal baseSalaryMin, BigDecimal baseSalaryMax, String salaryCurrency,
    Integer totalJobOpenings,
    URI url,                              // backlink for partner jobs
    String identifier) {}                 // externalJobRef for partner jobs
public record CanonicalLocation(String governorate, String locality) {}
```

| ID | Behaviour |
|---|---|
| K-08 | The records do **no** business validation (that is BC-07 `JobPostingSchemaCompliance`); list components are defensively copied to unmodifiable lists (`null` list → empty list); records are value-equal. |

Rules: compliance logic (required fields, `ContractType` → `employmentType` mapping, G-XQ-38) lives only in the BC-07 domain and is exposed through `org.jobsite.jobposting.contracts.api.JobPostingSchemaCompliance { ComplianceResultView check(CanonicalJobPosting job); StandardJobSchemaView standardSchema(); }`. BC-08 calls it through its own port and adapter. No module defines its own copy of these records, and BC-07 has no `contracts.schema` package (R25).

### §5.3 Result and Error — `org.jobsite.buildingblocks.domain`

```java
public enum ErrorKind { VALIDATION, NOT_FOUND, FORBIDDEN, UNAUTHENTICATED, CONFLICT, INVALID_STATE, RATE_LIMITED, UNAVAILABLE }

public record Error(String code, String message, ErrorKind kind) {
  // canonical ctor: K-20 code matches ^[A-Z][A-Z0-9]*(_[A-Z0-9]+)+$, message non-blank, kind non-null, else IllegalArgumentException
  public static Error validation(String code, String message);
  public static Error notFound(String code, String message);
  public static Error forbidden(String code, String message);
  public static Error unauthenticated(String code, String message);
  public static Error conflict(String code, String message);
  public static Error invalidState(String code, String message);
  public static Error rateLimited(String code, String message);
  public static Error unavailable(String code, String message);
}

public sealed interface Result<T> permits Result.Success, Result.Failure {
  record Success<T>(T value) implements Result<T> {}      // value may be null only for Result<Void>
  record Failure<T>(Error error) implements Result<T> {}  // error non-null

  static <T> Result<T> success(T value);
  static Result<Void> success();
  static <T> Result<T> failure(Error error);

  boolean isSuccess();
  boolean isFailure();
  T value();                                              // on Failure: IllegalStateException
  Error error();                                          // on Success: IllegalStateException
  <U> Result<U> map(Function<? super T, ? extends U> f);
  <U> Result<U> flatMap(Function<? super T, Result<U>> f);
  Result<T> ensure(Predicate<? super T> condition, Error ifFalse);
  <R> R fold(Function<? super T, ? extends R> onSuccess, Function<Error, ? extends R> onFailure);
  Result<T> onSuccess(Consumer<? super T> action);
  Result<T> onFailure(Consumer<Error> action);
  static Result<Void> firstFailure(Result<?>... results); // first failure in argument order, else success()
}
```

Note: `Error` shadows `java.lang.Error`; always import `org.jobsite.buildingblocks.domain.Error` explicitly. The template's "`Error(code, message)`" is this record with **three** fields `code`, `message`, `kind`; packages state the code and its HTTP status, and the builder picks the matching factory (FND-Q18). `Result`, `Error` and `ErrorKind` are the only `buildingblocks.domain` types that `contracts.api` may use (R3 as amended, G-XQ-02); e.g. BC-11 `MatchingPolicyAdminApi` returns `Result<Integer>` instead of a module-specific outcome type.

| ID | Behaviour |
|---|---|
| K-20 | `Error` rejects malformed codes (`"bad"`, `"job_posting_x"`, `"JOBPOSTING"`), blank messages and null kind. |
| K-21 | `success(v).value() == v`; `failure(e).error() == e`; wrong accessor throws `IllegalStateException`; `failure(null)` throws NPE. |
| K-22 | `map` / `flatMap` / `ensure` apply only on success; a failure passes through unchanged and the function is not invoked. |
| K-23 | `fold`, `onSuccess`, `onFailure` invoke exactly the matching branch. |
| K-24 | `firstFailure` returns the first failure in argument order, or `success()` if none. |
| K-25 | `Result` and `Error` are value-equal (records). |

### §5.4 Integration event types — `org.jobsite.buildingblocks.contracts` (`building-blocks-kernel`, JDK only)

```java
public interface IntegrationEvent {
  String aggregateId();          // partition / ordering key; UUID string, or composite "a:b" (e.g. Match)
}

@Retention(RUNTIME) @Target(TYPE)
public @interface IntegrationEventType {
  String name();                 // Event Map name, e.g. "JobPublished"
  int version() default 1;       // schema version (§6.5)
  String aggregateType();        // TD aggregate root, e.g. "JobPosting"
}

public record EventEnvelope<E extends IntegrationEvent>(
    UUID eventId, String eventType, int version, Instant occurredAt,
    String aggregateType, String aggregateId,
    UUID correlationId, UUID causationId /* nullable */, E payload) {}

public final class IntegrationEvents {
  public static IntegrationEventType typeOf(Class<? extends IntegrationEvent> c); // missing annotation -> IllegalArgumentException
}

// Paged results in contracts.api (XR-30); same shape as REST collections (§3.6)
public record Page<T>(List<T> items, int page, int size, long totalItems) {
  public static <T> Page<T> empty(int page, int size);
}
```

| ID | Behaviour |
|---|---|
| K-30 | `EventEnvelope` rejects null `eventId`, `eventType`, `occurredAt`, `aggregateType`, `aggregateId`, `correlationId`, `payload`; `version ≥ 1`; `causationId` may be null. |
| K-31 | `IntegrationEvents.typeOf` returns the annotation; a record without it fails with `IllegalArgumentException`. |
| K-32 | `Page` rejects `page < 0`, `size < 1`, `totalItems < 0` and null `items` with `IllegalArgumentException`/NPE; `items` is an unmodifiable copy; `empty(p, s)` has no items and `totalItems = 0`. |

### §5.5 Application building blocks — `org.jobsite.buildingblocks.application` (`building-blocks-application`, JDK only)

```java
// Commands and queries
public interface Command<R> {}
public interface Query<R> {}
public interface CommandHandler<C extends Command<R>, R> { Class<C> commandType(); Result<R> handle(C command); }
public interface QueryHandler<Q extends Query<R>, R>     { Class<Q> queryType();   Result<R> handle(Q query); }
public interface CommandBus { <R> Result<R> send(Command<R> command); }
public interface QueryBus   { <R> Result<R> ask(Query<R> query); }

// Integration event handling
public interface IntegrationEventHandler<E extends IntegrationEvent> {
  Class<E> eventType();
  String name();                                   // stable, unique: "<folder>.<HandlerClass>", e.g. "matching.OnJobPaused"
  Result<Void> handle(EventEnvelope<E> envelope);
}

// Publishing (port; implemented by the outbox in infrastructure)
public interface EventPublisher {
  void publish(IntegrationEvent event);            // appends to the module's outbox in the CURRENT transaction
  void publishAll(Collection<? extends IntegrationEvent> events);   // keeps order
}

// Handler registration
public record ModuleId(String folder) {           // e.g. "job-posting"; schema() = "job_posting"
  public String schema();
}
public record HandlerSet(ModuleId module,
                         List<CommandHandler<?, ?>> commandHandlers,
                         List<QueryHandler<?, ?>> queryHandlers,
                         List<IntegrationEventHandler<?>> eventHandlers) {}

// Message context (correlation)
public record MessageContext(UUID correlationId, UUID causationId /* nullable */, Actor actor) {}
public interface MessageContextHolder { MessageContext current(); }

// Security: Role, Actor, ActorType, CurrentUser live in org.jobsite.buildingblocks.sharedkernel (§5.2, G-XQ-03)
```

| ID | Behaviour |
|---|---|
| K-40 | `CommandBus.send` routes to exactly one registered handler for the command's class. Registering two handlers for the same command type fails at startup with `IllegalStateException`; sending an unregistered command throws `IllegalStateException`. Same for `QueryBus`. |
| K-41 | Each top-level `send` runs in **one transaction** (nested cross-module sends: K-47). If the handler returns `Success`, the transaction commits (aggregate rows + outbox rows together). If it returns `Failure`, the transaction is **rolled back** (no aggregate change, no outbox row) and the failure is returned. If it throws, the transaction is rolled back and the exception propagates. |
| K-42 | `QueryBus.ask` runs in a read-only transaction; a query handler cannot append to the outbox (`EventPublisher.publish` inside a query → `IllegalStateException`). |
| K-43 | `EventPublisher.publish` outside an active command/handler transaction throws `IllegalStateException` (bug, not an expected failure). |
| K-44 | `MessageContext` during `send`: `correlationId` = incoming `X-Correlation-Id` or a new UUID; during event handling: `correlationId` = the incoming envelope's `correlationId`, `causationId` = the incoming `eventId`. Every envelope published while handling inherits these values. |
| K-45 | `Actor.guest()` has roles `{GUEST}`, no user id, `mfaVerified=false`; `Actor.system()` has no roles, type `SYSTEM`. `Role.isAdministrative()` is true exactly for ADMIN, VERIFICATION_OFFICER, CONTENT_EDITOR, MATCHING_POLICY_OWNER. |
| K-46 | `ModuleId("job-posting").schema()` = `"job_posting"`; folder must match `^[a-z]+(-[a-z]+)*$`. |
| K-47 | **Nested cross-module calls (G-XQ-20, XR-29).** A `CommandBus.send` whose handler belongs to module B, issued while a handler transaction of module A (A ≠ B) is active (typically A's `infrastructure.adapter` calling B's `contracts.api`, whose implementation sends B's command), runs in a **new transaction** (`REQUIRES_NEW`): A's transaction is suspended, B commits or rolls back on its own (K-41 rules applied to B), and B's `Result` is returned to A. A later rollback of A does not undo B's committed change and outbox rows. A nested `QueryBus.ask` **joins** the outer transaction read-only for the callee (K-42 still applies: `publish` inside the query → `IllegalStateException`). A handler MUST NOT `send` a command of its **own** module (one handler per transaction); that attempt throws `IllegalStateException`. `MessageContext` (correlation, actor) propagates into the nested call; its `causationId` is unchanged. |
| K-48 | **Scheduler sends under a given context (Q-BC01-P02).** A scheduled job (no HTTP request, no inbox envelope) may run a **top-level** `send` under a `MessageContext` it supplies (`correlationId`, `causationId`, `Actor.system()`), e.g. to correlate a purge acknowledgement with the originating event. The send follows K-41 (one transaction) and every envelope published during it carries the supplied `correlationId`/`causationId`. The exact kernel API is defined by the builder in `building-blocks-application`; packages cite this decision, not a method name. Users: BC-01 purge acknowledgement, BC-04 `AccountDeletionReconciler`. |

Consequence for orchestrating handlers (e.g. BC-14 routed admin commands): call the owner first, then write the own aggregate/audit in the outer transaction after the owner returns. A crash between the two loses one audit entry, which is logged at WARN with the correlation id (accepted, G-XQ-20).

### §5.6 Module assembly contract

- `<Pkg>ApplicationModule.handlers(<Pkg>Dependencies deps)` returns the module's `HandlerSet`. It is the **only** place handlers are constructed; the Spring config and the locked acceptance tests both call it, so wiring is single-sourced.
- `<Pkg>Dependencies` is a record whose components are the module's repository interfaces, domain ports, `Clock clock`, `IdGenerator ids` and `EventPublisher events`. Each package §10 lists its components in order.
- In production, `building-blocks-infrastructure` provides `TransactionalCommandBus`, `TransactionalQueryBus` and the inbox processor; they collect every `HandlerSet` bean. In acceptance tests, `building-blocks-testing` provides `InMemoryBus.of(HandlerSet...)` with the same routing and "roll back on failure" semantics over in-memory fakes (§10.3).

### §5.7 Outbox and inbox abstractions — `org.jobsite.buildingblocks.application.messaging` (SPI, JDK only)

```java
public interface OutboxStore {
  void append(ModuleId module, EventEnvelope<?> envelope);              // inside the current transaction
  List<OutboxRecord> fetchPending(ModuleId module, int limit);          // ordered by position, locks rows (SKIP LOCKED)
  void markPublished(ModuleId module, UUID eventId, Instant at);
  void markFailed(ModuleId module, UUID eventId, String error, Instant nextAttemptAt);
}
public record OutboxRecord(long position, EventEnvelope<?> envelope, int attempts) {}

public interface MessageTransport {                                     // broker seam (§6.2)
  void deliver(ModuleId source, OutboxRecord record);                   // in-process: fan out to subscriber inboxes
}

public interface InboxStore {
  boolean receive(ModuleId subscriber, String handlerName, ModuleId source, OutboxRecord record); // false if (eventId, handler) exists
  List<InboxRecord> fetchReady(ModuleId subscriber, int limit, Instant now);                      // respects per-aggregate order (§6.3)
  void markProcessed(ModuleId subscriber, UUID eventId, String handlerName, Instant at);
  void markRejected(ModuleId subscriber, UUID eventId, String handlerName, Error error, Instant at);
  void markFailed(ModuleId subscriber, UUID eventId, String handlerName, String error, Instant nextAttemptAt);
  void markDead(ModuleId subscriber, UUID eventId, String handlerName, String error, Instant at);
}
public record InboxRecord(UUID eventId, String handlerName, ModuleId source, long sourcePosition,
                          EventEnvelope<?> envelope, int attempts, InboxStatus status) {}
public enum InboxStatus { RECEIVED, PROCESSED, REJECTED, FAILED, DEAD }

public interface SubscriptionRegistry {
  List<Subscription> subscribersOf(String eventType);                  // built from all HandlerSets at startup
}
public record Subscription(ModuleId subscriber, String handlerName, String eventType) {}

public interface EventTypeRegistry {
  Class<? extends IntegrationEvent> resolve(String eventType, int version); // unknown -> IllegalStateException
}
```

`building-blocks-infrastructure` implements these: `JdbcOutboxStore`, `JdbcInboxStore`, `InProcessMessageTransport`, `OutboxRelay`, `InboxProcessor`, `OutboxEventPublisher` (per module, from `EventPublisherFactory.forModule(ModuleId)`), `JacksonEventSerializer`. Behaviours K-50… are in §6.

### §5.8 Infrastructure building blocks — `org.jobsite.buildingblocks.infrastructure` (Spring)

| Type | Responsibility |
|---|---|
| `KernelInfrastructureConfiguration` | `@Configuration` imported by the host: `Clock` (UTC), `IdGenerator`, buses, relay, inbox processor, `ObjectMapper`, problem handler, security filter chain, `ModuleFlywayMigrator` |
| `ModuleDescriptor(ModuleId id, String flywayLocation)` | bean each `<Pkg>ModuleConfiguration` declares; drives Flyway (§7.4) and the outbox/inbox polling set |
| `TransactionalCommandBus`, `TransactionalQueryBus` | K-40…K-44 and K-47 using `TransactionTemplate` (`PROPAGATION_REQUIRED` for top-level sends, `PROPAGATION_REQUIRES_NEW` for nested cross-module sends, `PROPAGATION_SUPPORTS` + read-only for nested asks) |
| `OutboxEventPublisher` | builds the `EventEnvelope` (eventId from `IdGenerator`, `occurredAt` from `Clock`, type/version/aggregateType from `@IntegrationEventType`, aggregateId from the event, correlation/causation from `MessageContext`) and calls `OutboxStore.append` |
| `OutboxRelay`, `InboxProcessor` | §6.2, §6.3 |
| `JacksonEventSerializer` | serializes payloads to `jsonb`; every `TypedId` ⇄ UUID string; `Identifier` records with one `String value` ⇄ string; `FAIL_ON_UNKNOWN_PROPERTIES=false` (tolerant reader, §6.5) |
| `ProblemDetailsAdvice` | §9 mapping, `@RestControllerAdvice` |
| `ResultResponses` | helper used by controllers: `ResponseEntity<?> ok(Result<T>, Function<T,?> mapper)`, `created(Result<T>, Function<T,URI>)`, `noContent(Result<Void>)` → failures become problem+json |
| `SpringSecurityCurrentUser` | `sharedkernel.CurrentUser` over the `SecurityContext` (§8); the only `CurrentUser` implementation (no module provides one, R25) |
| `PublicEndpoint` | annotation for GUEST endpoints (R17) |
| `RandomIdGenerator` | `UUID.randomUUID()` |

### §5.9 Test fixtures — `org.jobsite.buildingblocks.testing` (`building-blocks-testing`)

`MutableClock` (fixed `Instant`, `advance(Duration)`), `SequentialIdGenerator` (deterministic UUIDs), `RecordingEventPublisher` (captures published integration events in order; `events()`, `eventsOfType(Class)`, `clear()`), `InMemoryBus.of(HandlerSet...)` (K-40, K-41, K-47 semantics; on `Failure` discards events recorded during that send only, so a nested send's events survive an outer failure), `TestActors` (`jobSeeker(UserAccountId)`, `employerOwner(...)`, `admin(boolean mfa)`, …), `PostgresTestContainer` (singleton `postgres:16-alpine` with `@ServiceConnection`), `OpenSearchTestContainer`, `EnvelopeFactory` (builds envelopes for subscriber tests). Fixtures are tested in `tests/kernel` like the rest of the kernel.

---

## §6 Events and messaging

### §6.1 Envelope

From TD §2.1 (EM §7.5 lists the same core fields). Java type: `EventEnvelope<E>` (§5.4).

| Field | Java type | DB column (`outbox`/`inbox`) | Rule |
|---|---|---|---|
| `eventId` | `UUID` | `event_id uuid` | unique per event; the dedupe key |
| `eventType` | `String` | `event_type varchar(100)` | Event Map name (§3.8) |
| `version` | `int` | `event_version int` | ≥ 1, from `@IntegrationEventType.version` (§6.5) |
| `occurredAt` | `Instant` | `occurred_at timestamptz` | from the injected `Clock` at publish time |
| `aggregateType` | `String` | `aggregate_type varchar(100)` | TD aggregate root name |
| `aggregateId` | `String` | `aggregate_id varchar(200)` | ordering/partition key (TD §2 rule 6) |
| `correlationId` | `UUID` | `correlation_id uuid` | one user journey (K-44) |
| `causationId` | `UUID` (nullable) | `causation_id uuid null` | event or command that caused it |
| `payload` | the integration event record | `payload jsonb` | IDs + minimum fields; no personal data (R18) |

### §6.2 Transactional outbox

1. **Same transaction (TD §2 rule 4, EM §7.1).** A command handler saves its aggregate through its repository and calls `EventPublisher.publish(...)`; both writes go to the module's schema in the transaction opened by `TransactionalCommandBus`. If the handler fails or throws, neither the aggregate change nor the outbox row exists.
2. **One transaction = one aggregate** (TD §2 rule 2). A transaction writes only its own module's schema (a nested cross-module send gets its own transaction, K-47).
   **Named exceptions (G-XQ-19, XR-37).** Several aggregates **of one module** may be written in one transaction only when no invariant spans them **and** the module's package names the exception. The complete list for Phase 1:

   | Module | Exception | Bound |
   |---|---|---|
   | BC-02 taxonomy | Taxonomy release publish (all items of the release + the release record) | one release |
| BC-03 document-language | Seeker document purge on #8 (Q-BC03-PL-07) | all documents of one seeker |
   | BC-01 identity-access | One `UserAccount` and its own records (`OtpChallenge`, `UserSession`, `MfaEnrollmentTicket`, `AccessLogEntry`) in one transaction (P3-BC01-B1) | one user account |
   | BC-09 cv-job-analysis | Seeker purge on #8 (all of the seeker's parsed resumes and matching profile) | one seeker |
   | BC-11 matching | Recalculation chunk (match rows of one seeker or one job) | ≤ 200 aggregates per transaction |
   | BC-11 matching | Seeker purge on #8 (matches, shortlist entries, talent-pool entries of the seeker) | one seeker |
   | BC-11 matching | Recommendations of one seeker (weekly issue, at most 10; open recommendations of one seeker-job pair on #40 / dismiss) | one seeker |
   | BC-13 application-tracking | Seeker purge on #8 (all applications of the seeker, their `profile_snapshot` rows, the seeker's `applicant_visibility` row and the `purged_seeker` tombstone) | one seeker |
   | BC-12 job-discovery | Alert state change on #9 / #48 (`SeekerAlertState` and all `SavedSearch` rows of the seeker; the flag on the saved search is a copy, G-XQ-19) | one seeker |
   | BC-12 job-discovery | Seeker purge on #8 (interested list, saved searches, saved-search matches, alert state, the `purged_seeker` tombstone) | one seeker |
   | BC-12 job-discovery | Alert fan-out of one published job on #22 (`saved_search_match` rows and #33 outbox rows) | one job, at most `jobsite.job-discovery.alerts.max-per-job` (default 1000) |
   | BC-14 back-office | All `AdminAuditEntry` steps of one admin action (one `correlationId`) plus at most one `ModerationCase` or `SystemSetting` | one admin action (N audit entries for N members of one employer); the module's non-aggregate work items and read models (verification queue entry, admin follow-up) written by the same action are not counted |
   | BC-15 notification | Dispatch of one source event: per recipient the `InAppNotification`, `Delivery` and `DigestItem` rows of that recipient (`OnJobApplied` dispatches two audiences: one seeker and all members of one employer) | one source event; one seeker, or all members of one employer (member count of that employer) |
   | BC-15 notification | Seeker deletion on #8: `DeletionConfirmation`, the "request received" `Delivery`, delete of the seeker's `NotificationPreferences`, `InAppNotification` and `DigestItem` rows, other PENDING `Delivery` rows of the seeker set to SKIPPED | one seeker |
   | BC-15 notification | Deletion completion on #53: `DeletionConfirmation.complete` and the final `Delivery` | one seeker |
   | BC-15 notification | Deletion snapshot erase (final status of the #53 `Delivery`, or the daily sweeper): `DeletionConfirmation.erase` and anonymisation of all `Delivery` rows of the seeker | one seeker |
   | BC-15 notification | Digest send: one digest `Delivery` and the recipient's `DigestItem` rows (marked digested, or deleted for a tombstoned seeker) | one recipient |
   | BC-15 notification | Mark all read: the unread `InAppNotification` rows of one user | one user |
   Note: `SendDelivery` final failure (`Delivery` + outbox #44) is §6.2 item 1, not an exception; `DeliveryRepository.claimDue` is a single-statement scheduling lease.

   Any other multi-aggregate write is a review finding (BLOCKING). A new exception needs a question in `build/questions.md`.
3. **Table** (created in every schema by kernel migration `db/kernel/V0_1__outbox_inbox.sql`):

```sql
CREATE TABLE outbox (
  position        bigint GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
  event_id        uuid         NOT NULL UNIQUE,
  event_type      varchar(100) NOT NULL,
  event_version   int          NOT NULL,
  aggregate_type  varchar(100) NOT NULL,
  aggregate_id    varchar(200) NOT NULL,
  occurred_at     timestamptz  NOT NULL,
  correlation_id  uuid         NOT NULL,
  causation_id    uuid,
  payload         jsonb        NOT NULL,
  status          varchar(20)  NOT NULL DEFAULT 'PENDING',  -- PENDING | PUBLISHED
  attempts        int          NOT NULL DEFAULT 0,
  next_attempt_at timestamptz,
  last_error      text,
  published_at    timestamptz
);
CREATE INDEX outbox_pending_idx ON outbox (status, position) WHERE status = 'PENDING';
```

4. **Relay (stage 1).** `OutboxRelay` polls every registered module schema (`fixedDelay` 200 ms, plus an immediate wake-up after each commit via `TransactionSynchronization.afterCommit`), reads `PENDING` rows in `position` order with `FOR UPDATE SKIP LOCKED` (batch 100), and hands each to `MessageTransport.deliver`. The in-process transport writes one `inbox` row per subscription (`SubscriptionRegistry`) into each **subscriber's** schema, one short transaction per subscriber, then marks the outbox row `PUBLISHED`. Events without subscribers are marked `PUBLISHED`. If delivery fails, `attempts++`, `next_attempt_at` per the backoff in §6.3, and later rows **of the same aggregate** are held back until it succeeds (order per aggregate).
5. **Broker seam.** Replacing `InProcessMessageTransport` by a Kafka/RabbitMQ transport (partition key = `aggregateId`) and a consumer that calls `InboxStore.receive` changes no module code.
6. **Retention (decided, G-XQ-16).** `PUBLISHED` rows of business events are kept permanently: they are the event history that EM §1 "Phase 2 readiness" and EM §7.7 require. Activity events (#29, #30, #37) and activity records follow FR-118: a scheduled purge deletes them after `jobsite.retention.activity-days` (default **365**). Permanent retention is safe for privacy because payloads carry IDs and minimum fields only, and never free text from user documents (§3.8, XR-05).
7. **No free text from documents in payloads (XR-05, G-XQ-05).** An event payload never contains text extracted from a CV or other user document, nor parsed field values. The reviewer checks this in addition to R18 (R18 checks component names only).

| ID | Behaviour |
|---|---|
| K-50 | After a successful `send`, the aggregate row and one outbox row per published event exist, with envelope fields as in §6.1 and status `PENDING`. |
| K-51 | After a failed or throwing `send`, there is no outbox row and no aggregate change. |
| K-52 | Outbox rows of one module are delivered in `position` order; events with the same `aggregateId` are never delivered out of order, even when an earlier one fails and is retried. |
| K-53 | A delivered event appears exactly once per subscription in each subscriber's inbox, and the outbox row becomes `PUBLISHED` only after all subscriber inboxes have it. |
| K-54 | An event type with no subscribers is marked `PUBLISHED`. |
| K-55 | End to end, a published event reaches a subscriber handler within 1 s under no load (supports the 5 s NFR-03 budget). |

### §6.3 Inbox, idempotent handlers, ordering, retries, dead letter

1. **Table** (every schema, same kernel migration):

```sql
CREATE TABLE inbox (
  event_id        uuid         NOT NULL,
  handler_name    varchar(200) NOT NULL,
  source_module   varchar(50)  NOT NULL,
  source_position bigint       NOT NULL,
  event_type      varchar(100) NOT NULL,
  event_version   int          NOT NULL,
  aggregate_type  varchar(100) NOT NULL,
  aggregate_id    varchar(200) NOT NULL,
  occurred_at     timestamptz  NOT NULL,
  correlation_id  uuid         NOT NULL,
  causation_id    uuid,
  payload         jsonb        NOT NULL,
  status          varchar(20)  NOT NULL DEFAULT 'RECEIVED', -- RECEIVED | PROCESSED | REJECTED | FAILED | DEAD
  attempts        int          NOT NULL DEFAULT 0,
  next_attempt_at timestamptz,
  last_error      text,
  received_at     timestamptz  NOT NULL,
  processed_at    timestamptz,
  PRIMARY KEY (event_id, handler_name)
);
CREATE INDEX inbox_ready_idx ON inbox (status, next_attempt_at, source_position);
CREATE INDEX inbox_order_idx ON inbox (handler_name, source_module, aggregate_type, aggregate_id, source_position);
```

2. **Dedupe by `eventId`** (TD §2 rule 5, EM §7.2). `receive` inserts with `ON CONFLICT (event_id, handler_name) DO NOTHING`; a duplicate delivery is a no-op. The handler runs only for `RECEIVED` or due `FAILED` rows.
3. **Processing (stage 2).** `InboxProcessor` polls each module's inbox (200 ms + wake-up), and for each ready row opens **one transaction in the subscriber's schema** that: deserializes the payload (`EventTypeRegistry`), sets `MessageContext` (K-44, actor `SYSTEM`), calls the handler, applies the result, and updates the row status — all together. A handler's own aggregate changes and outbox rows commit with the status update, so a crash re-runs the handler with nothing half-done.
4. **Handlers MUST be idempotent** at the business level too (e.g. `JobPublished` is reused for publish/resume/renew/reinstate/import, Q-GAP-04: consumers **upsert**). The inbox guarantees at-most-once *successful* processing per handler; the handler guarantees that re-processing after a crash is harmless.
5. **Ordering per aggregate** (TD §2 rule 6, EM §7.3). A row is ready only if no row for the same `(handler_name, source_module, aggregate_type, aggregate_id)` with a lower `source_position` is in `RECEIVED`, `FAILED` or `DEAD`.
6. **Result handling.**

| Handler outcome | Row status | Retry | Blocks later events of same aggregate |
|---|---|---|---|
| `Success` | `PROCESSED` | — | no |
| `Failure` with kind `UNAVAILABLE` | `FAILED` | yes | yes, until processed |
| `Failure` with any other kind (business rejection) | `REJECTED` (error code stored in `last_error`) | no | no |
| exception | `FAILED` | yes | yes |
| `FAILED` after `max-attempts` | `DEAD` | no (manual replay) | **yes** (parked, ordering preserved) |

7. **Retries.** Backoff after attempt n: 1 s, 5 s, 30 s, 2 min, 10 min, then 10 min; `jobsite.messaging.max-attempts=10` (configurable).
8. **Dead letter.** `DEAD` rows are the dead-letter queue (one per schema). They are counted in the metric `jobsite.inbox.dead{module,handler}` and the `messaging` health detail (health stays `UP`). List and replay: actuator endpoints `GET /actuator/inbox` and `POST /actuator/inbox/{module}/{eventId}/{handler}/replay` (the replay resets the row to `RECEIVED`, `attempts=0`). **Enabled in all profiles (Q-SAGA-02, Q-SAGA-02-impl):** caller must hold ADMIN with `mfaVerified=true`; every replay is logged (INFO) with the admin ID, module, `eventId` and handler. In production the actuator runs on a separate management port (`MANAGEMENT_PORT`, default 8081, not exposed publicly), and startup fails outside `local`/`docker`/`it` if the management port is not separate from the application port. `local` and `docker` keep actuator on the application port (developer machines only; the locked kernel test and the smoke check use it there).

| ID | Behaviour |
|---|---|
| K-60 | Delivering the same envelope twice to the same handler results in one handler invocation and one `PROCESSED` row. |
| K-61 | Two handlers in different (or the same) modules subscribed to one event each get their own inbox row and invocation. |
| K-62 | If a handler throws, its aggregate changes and outbox rows are rolled back, the row becomes `FAILED` with `attempts=1`, and it is retried after the backoff. |
| K-63 | A later event for the same aggregate is not handled while an earlier one is `FAILED` or `DEAD`; events for other aggregates continue. |
| K-64 | A business `Failure` marks the row `REJECTED` with the error code, is not retried and does not block later events. |
| K-65 | After `max-attempts` failures the row is `DEAD`; replay resets it and processing resumes in order. |
| K-66 | Events published by a handler carry `correlationId` of the incoming event and `causationId` = incoming `eventId`. |

### §6.4 One schema per module, no cross-schema foreign keys

1. Each module owns exactly one PostgreSQL schema (§2.1) and only its own `infrastructure` reads or writes it.
2. **No cross-schema foreign keys, joins, views or functions.** References to other modules' aggregates are plain ID columns (TD §2 rule 1). Checked by R22–R24 and by the architect review.
3. A module needing another module's data either keeps a **local projection** built from that module's events (e.g. Matching, TD §5.1, D8) or calls the owner's `contracts.api` through a port (EM §6).
4. All schemas live in one database `jobsite` in Phase 1 (one DataSource, one application DB user, FND-Q16). Nothing in the code may assume that, so a module can move to its own database later.
5. Process-manager state (sagas, e.g. AccountDeletion) lives in the owning module's schema like any aggregate.

### §6.5 Versioning (Q-PROC-01 decided 2026-11-30: additive-only)

Decided by the human at G0 (§H, FND-Q01 resolved); EM §7 rule 4:

1. **Additive-only.** A published event type may only gain **optional** (nullable) fields. Fields are never removed, renamed or re-typed, and their meaning never changes (EM §7.4).
2. Each additive change increments `@IntegrationEventType.version` (starts at 1). The relay stores the version in the envelope.
3. **Tolerant readers.** Consumers ignore unknown fields (`FAIL_ON_UNKNOWN_PROPERTIES=false`) and treat a missing newer field as absent (never guessed, TD §2 rule 10). A consumer MUST accept every version ≥ the one it was written for.
4. **Breaking change = new event type** named `<EventName>V2` (new record, new `name`). The publisher emits both types until every consumer has migrated; the old type is then deprecated through `build/questions.md`, never silently removed.
5. Contracts are locked after G2; any change to a locked contract goes through `build/questions.md` (publisher's package is the source of truth, `BUILD_ORCHESTRATOR.md` §7.3 rule).
6. **Version 1 baseline (G-XQ-08).** Every event ships at `version = 1`. The payload fields that publishers added beyond the original EM "key payload" column before the lock (#18 weights/reason/rolledBackFromVersion, #33 delivery, #35 sourceName, #37 occurredAt, #38 auditEntryId/outcome, #40 employerId, #41 jobSeekerId (nullable only after a purge, CX-09)/jobPostingId/employerId, and per CX-13: #10 detectedLanguage/taxonomyVersion, #11 parsedResumeId, #20 activatedAt, #29 the flat `criteria` record of CX-08) and the payload fixes of the EM re-sync (#10 IDs and counts only, #34 `organizationName`, #43 `userAccountId`) are **version 1** fields, not additive changes. The new events #48–#53 also start at version 1.
7. **Enum constants are not additive (CX-07, decided at G2).** Adding a constant to an enum that appears in an event payload (directly or nested, e.g. `AccountType` #45, `PostingSourceType` #22, `PurgeContext` #46, `TaxonomyItemType`/`ChangeType` #36, `Language` #1/#10) is a **breaking** change and needs a new `<Event>V2` per item 4. Reason: these are closed sets, the event serializer does not map unknown constants, and an older consumer would fail to deserialise (row FAILED, then DEAD) or could not act correctly (e.g. an unknown `PurgeContext` cannot be counted as an ack). Removing or renaming a constant is breaking as well. Fields typed as `String` with documented values (`status`, `visibility`, `delivery`, `signalType`, `method`) are not enums; a new documented value there is a change of meaning and goes through `build/questions.md`. The rule does not apply to enums used only in `contracts.api` (e.g. BC-02 `ReferenceListKey`), where a new constant is an additive API change.
8. **Wire format of value objects (CX-02, CX-03).** Single-component `Identifier` records serialise as their UUID/String value (G-XQ-44). A single-component value-object record whose component is `long` (kernel `TaxonomyVersion`) serialises as a JSON **number** and is read back through its canonical constructor (K-12 validation runs); `KernelJacksonModule` implements this. Every contract field that holds a taxonomy version uses `TaxonomyVersion`, never a raw `long`.

---

## §7 Local environment

### §7.1 `docker-compose.yml` services (written in step 1.1)

| Service | Image | Host port | Compose profile | Phase 1 role |
|---|---|---|---|---|
| `postgres` | `postgres:16-alpine` (or newer stable) | 5432 | default | DB `jobsite`, user/password `jobsite`/`jobsite` (local only); volume `pgdata` |
| `opensearch` | `opensearchproject/opensearch:2` (latest 2.x) | 9200 | default | single node, `discovery.type=single-node`, security plugin disabled locally; volume `osdata` |
| `app` | built from `src/host/Dockerfile` (Java 21 JRE) | 8080 | default | the modular monolith, profile `docker` |
| `keycloak` | `quay.io/keycloak/keycloak` (latest) | 8180 | `full` (not started by default) | real OIDC IdP for later; Phase 1 uses the stub |
| `minio` | `minio/minio` (latest) | 9000 / 9001 | `full` | real object store for later; Phase 1 uses the local file store |

`docker compose up` starts `postgres`, `opensearch`, `app`; `docker compose --profile full up` adds Keycloak and MinIO. `app` waits for healthy `postgres` and `opensearch` (`depends_on: condition: service_healthy`). The headless CMS (G-XQ-22) is an external system; it is not part of `docker-compose.yml` in Phase 1 (the stub `ContentReader` is used, §7.3).

### §7.2 Spring profiles and configuration

| Profile | Used by | Settings |
|---|---|---|
| *(none)* | base `application.yml` | common settings; Flyway auto-config off (`spring.flyway.enabled=false`); `spring.jpa.open-in-view=false`; `hibernate.jdbc.time_zone=UTC`; actuator exposes `health,info` |
| `local` | developer running the host from Gradle (`./gradlew :host:bootRun --args='--spring.profiles.active=local'`) | `localhost:5432`, `localhost:9200`; `jobsite.security.mode=stub`; actuator also exposes `inbox`, `metrics`, `flyway` |
| `docker` | the `app` container | hostnames `postgres`, `opensearch`; `jobsite.security.mode=stub`; same actuator exposure as `local` |
| `it` | integration and system tests | Testcontainers via `@ServiceConnection`; relay/inbox polling 50 ms; `jobsite.security.mode=stub` |

Adapter selection is by property, not by profile: `jobsite.adapters.<port>=stub|<real>` (e.g. `jobsite.adapters.identity-provider=stub`, `jobsite.adapters.content-reader=stub|cms`). Production profiles are out of scope for Phase 1.

**Two kinds of configuration** (G-XQ-15, G-XQ-16):

| Kind | Key format | Owner / change path | Examples |
|---|---|---|---|
| Application property (static, deploy time) | `jobsite.<area>.<key>` in `application.yml` | the module's `ModuleConfiguration` | `jobsite.retention.activity-days=365`, `jobsite.messaging.max-attempts=10`, `jobsite.matching.default-visibility=PUBLIC` |
| System setting (runtime, admin-managed, FR-42) | **`<module-folder>.<key>`**, kebab case, prefix = the consuming module's folder (§2.1) | stored and seeded by BC-14, which publishes `SystemSettingChanged` (#39); the consuming module reloads on #39 | `identity-access.deletion-contact-grace-minutes=60`, `identity-access.access-log-retention-days=365`, `cv-job-analysis.low-confidence-threshold=70` |

Rules: BC-14 seeds **every** system-setting key with its default (no consumer relies on a missing key). Phase 1 #39 consumers are IAM (`identity-access.*`) and CVA (`cv-job-analysis.*`); BC-10 and BC-15 use application properties (G-XQ-15). A system-setting key without a valid module-folder prefix is rejected by BC-14 with its own validation error.

Uploads: `spring.servlet.multipart.max-file-size=5MB` and `max-request-size=6MB` are the transport ceiling only; the per-purpose limits come from BC-03 `uploadPolicy(purpose)` (§7.3, G-XQ-21).

### §7.3 Generic adapters in Phase 1

| Port (owner) | Phase 1 adapter | Real adapter later |
|---|---|---|
| `IdentityProvider`, `ContactLookup` (BC-01) | **`StubIdentityProvider`**: users stored in schema `identity_access`; OTP is generated and verified normally; passwords hashed with BCrypt; TOTP secrets for administrative roles stored and verified locally (§8.4) | Keycloak (OIDC) |
| `IdentityMessageSender` (BC-01, G-XQ-43) | logging stub: activation/OTP, password-reset and employer-registration codes are logged at INFO (`OTP for <userAccountId>: ######`, `local`/`docker`/`it` only) and never travel in events | SMS gateway + SMTP |
| `CurrentUser` (kernel) | stub security mode (§8.2) | OIDC resource server (JWT from Keycloak) |
| `DocumentStore` (BC-03) | **`LocalFileDocumentStore`** under `${jobsite.storage.root:./data/documents}`; "signed URL" = time-limited HMAC token on `/api/v1/documents/{id}/content`; `publicUrl` only for purposes `COMPANY_LOGO` / `COMPANY_IMAGE`. **Upload policy single source** = BC-03 `uploadPolicy(purpose)` (G-XQ-21): CV 5 MB PDF/DOCX/TXT; supplementary 5 MB PDF/JPEG/PNG; company documents 5 MB PDF/JPEG/PNG; logo 2 MB PNG/JPEG; company images 2 MB PNG/JPEG, max 10. BC-04/BC-05 read it and keep no copy of the limits **Also in Phase 1 (Q-BC03-PL-03/04):** an S3 adapter (AWS SDK v2, integration-tested against MinIO via Testcontainers; MinIO in `docker-compose` for local use). The **runtime default stays `LocalFileDocumentStore`**; S3 is selected by configuration | managed S3 |
| `TextExtractor` (BC-03) | Apache Tika (embedded) for PDF/DOCX/TXT plus **Tesseract OCR `ara+eng`** for scanned PDFs/images (`TikaTesseractExtractionEngine`, Q-BC03-PL-03/04); fallback engine `tika` (no OCR) by configuration | external OCR service |
| `Translator` (BC-03) | stub returning the **source text tagged with its language** (unchanged, G-XQ-22; it does not return `…_TRANSLATION_UNAVAILABLE`) | MT service |
| `LanguageModel` (BC-09 `ResumeParser`) | deterministic rule-based stub | bought/OSS NLP |
| `GovernmentRegistry` (BC-05) | stub that **always returns `UNAVAILABLE`** → manual review is the default path (TD §7.3, D9) | registry ACL (Phase 2) |
| `NotificationGateway` (BC-15) | **logging stub** for SMS, email and in-app: logs `channel, recipientId, templateKey`, stores a delivery log row; never logs contact data. Channels per the policy below (Q-DOM-04) | SMTP/SES, SMS gateway, Novu |
| `PartnerJobFeed` (BC-08) | CSV/file import from `${jobsite.partner.import-dir:./data/partner-import}` (Q-DOM-02) | push/pull APIs (Phase 2) |
| `ContentReader` (BC-06) | **External headless CMS** (Strapi/Directus) does all authoring (G-XQ-22); BC-06 builds no authoring and only reads through its `ContentReader` port. Phase 1 adapter: `StubContentReader` serving seed content (news, articles, featured job IDs, onboarding guide) from classpath fixtures, bilingual `ar`/`en` | `CmsContentReader` over the CMS REST API (Spring `RestClient`), `jobsite.adapters.content-reader=cms` |
| Job search index (BC-12) | **OpenSearch** (real) | — |

**Notification channel policy** (Q-DOM-04 decided 2026-11-30, §H; FND-Q15 resolved). BC-15 owns the final event-to-channel mapping and must stay within this decision:

| Category | Channels | Sent by | Opt-out |
|---|---|---|---|
| Essentials: activation/OTP, password reset, employer registration code | **SMS** (+ email where the address is known) | **IAM** via `IdentityMessageSender` (not BC-15) | no |
| Essentials: account locked (#43) | **SMS + email** | BC-15 | no |
| Verification results (#21a, #21b, #49, #50), employer status (#21d, #51), matches/shortlists (#14, #15), saved-search alerts (#33), job expiry/suspension (#26, #28), application status (#40, #41), seeker deactivation/reactivation (#9, #48), CV parsing (#10, #11), deletion confirmation (#8 "request received", #53 final) | **email + in-app** (no SMS) | BC-15 | yes, per type (non-essential) |
| Weekly digest (#16) | **email + in-app** | BC-15 | yes |

Users may turn off non-essential email/in-app notifications per type; SMS is never used for non-essential messages.

### §7.4 Flyway per schema

1. Spring Boot's Flyway auto-configuration is disabled. `ModuleFlywayMigrator` (building-blocks-infrastructure) runs at startup, before the relay starts, once per `ModuleDescriptor` bean, in §2.1 order:
   `Flyway.configure().dataSource(ds).schemas(<schema>).defaultSchema(<schema>).createSchemas(true).table("flyway_schema_history").locations("classpath:db/kernel", "classpath:db/migration/<schema>").load().migrate()`.
2. `db/kernel/V0_1__outbox_inbox.sql` (unqualified table names) therefore creates `outbox` and `inbox` in every schema; module migrations start at `V1__…` (R22). Unqualified names land in the module schema because Flyway sets `search_path` to `defaultSchema`.
3. Integration tests run the same migrator against the Testcontainers database. R24 runs on that migrated database.
4. Migrations are append-only once merged; a change is a new `V<n+1>__…` file.

### §7.5 Health and smoke

- `GET http://localhost:8080/actuator/health` returns `200` and `{"status":"UP"}` when `db` (DataSource), `opensearch` (custom `OpenSearchHealthIndicator`) and `messaging` (relay running; details: pending outbox count, dead inbox count) are up. Liveness/readiness groups: `/actuator/health/liveness`, `/actuator/health/readiness`. Health is a `@PublicEndpoint`.
- Step 1.1 gate: `docker compose up -d` then `GET /actuator/health` → 200.
- `gate.sh smoke` (later waves): health + one happy path per deployed module.

---

## §8 Security and RBAC

### §8.1 Roles

The nine roles of §3.7 (enum in `buildingblocks.sharedkernel`). `Role.isAdministrative()` roles (ADMIN, VERIFICATION_OFFICER, CONTENT_EDITOR, MATCHING_POLICY_OWNER) are back-office roles. `GUEST` = unauthenticated caller (search, job detail, content). Account creation (G-XQ-13): staff accounts are created by ADMIN (one bootstrap ADMIN is seeded; MFA enrolment at first login); recruiters are existing IAM users added by the employer OWNER, and BC-05 calls `IdentityProvider.grantEmployerRole` / `revokeEmployerRole` (system caller); `PARTNER` exists in the enum, one user per partner holds it, but **no Phase 1 endpoint requires it** (CSV import, Q-DOM-02; FND-Q14 resolved). Custom roles are deferred (G-HQ-01).

### §8.2 How the user reaches the application layer

1. **Authentication** happens in `building-blocks-infrastructure`'s `SecurityFilterChain`.
   - `jobsite.security.mode=oidc`: OAuth2 resource server; JWT from the IdP; roles from the `realm_access.roles` claim (names of §3.7) → `ROLE_<name>`; `mfaVerified` = `amr` claim contains `mfa` or `otp`; `sub` = `UserAccountId`.
   - `jobsite.security.mode=stub` (local, docker, it only; refused at startup in any other profile): header `X-Stub-User: <userAccountId>;roles=JOB_SEEKER,EMPLOYER_OWNER;mfa=true`. `mfa` defaults to `false` when omitted. No header → GUEST. Missing credentials in stub mode → 401 `COMMON_UNAUTHENTICATED` (modules do not define their own `…_UNAUTHENTICATED` code, XR-39).
2. **Coarse role check at the API.** Each controller method has `@PreAuthorize("hasRole('…')")` / `hasAnyRole(…)` or `@PublicEndpoint` (R17). Missing/invalid credentials → 401 `COMMON_UNAUTHENTICATED`; wrong role → 403 `COMMON_FORBIDDEN`.
3. **Actor in the command.** The controller obtains `Actor` from the kernel `CurrentUser.actor()` (`org.jobsite.buildingblocks.sharedkernel.CurrentUser`, G-XQ-03) and puts it into the command or query record as the component `Actor actor` whenever the use case needs authorization or audit. Controllers **never** call IAM (BC-01 `contracts.api`) to learn who the caller is (R10); no module defines its own `CurrentUser` (R25). Identity mapping (G-XQ-12): the seeker's id is `JobSeekerId.forUserAccount(actor.userAccountId())`, an admin's id is `AdminId.forUserAccount(actor.userAccountId())`, and an employer id is obtained only through `EmployerMembershipReader` (§8.3). The application layer never touches Spring Security. Commands triggered by events or schedules use `Actor.system()`.
4. **Fine-grained checks in the application layer** (ownership, "only my company", "only my own profile"): the handler compares `actor` with the aggregate and returns `Error.forbidden("<MODULE>_…", …)`. Expected failures, so no exceptions.
5. Admin actions are commands to the owning module (TD §2 rule 8); the command carries the admin `Actor`, and Back-Office records `ModerationActionRecorded` (#38).

### §8.3 Employer ownership (Q-GAP-09)

1. BC-05 owns `EmployerMembership` (`userAccountId → employerId, role OWNER|RECRUITER`, TD §7.1) and exposes `org.jobsite.employer.contracts.api.EmployerMembershipReader` (signature in the BC-05 package §9.3, the provider is authoritative; expected shape after XR-19/XR-14: `Optional<EmployerMembershipView> findByUserAccountId(UserAccountId)`, `EmployerMembershipView(EmployerId employerId, UserAccountId userAccountId, String role, String employerStatus)`, `boolean isMember(UserAccountId, EmployerId)`, `boolean isOwner(UserAccountId, EmployerId)`, `List<UserAccountId> memberUserAccountIds(EmployerId)` (active members, OWNER first; used by BC-14 and BC-15, G-XQ-09)).
2. A consuming module (BC-07, BC-11, BC-13, …) declares its own port in `domain.port` (e.g. `EmployerMembershipPort`) and implements it in `infrastructure.adapter` by calling `EmployerMembershipReader` (§2.2 rule 2).
3. Check pattern in a handler: actor has `EMPLOYER_OWNER` or `EMPLOYER_RECRUITER` **and** the membership's `employerId` equals the resource's `employerId`; otherwise `Error.forbidden("<MODULE>_NOT_EMPLOYER_MEMBER", …)` (each package names its code). Owner-only actions (e.g. membership management in BC-05) additionally require membership role `OWNER`.
4. A user account belongs to at most one employer (TD §7.1 invariant 6), so the lookup is by user id.

### §8.4 MFA for administrative roles (NFR-22)

1. Any request whose actor holds an administrative role (ADMIN, VERIFICATION_OFFICER, CONTENT_EDITOR, MATCHING_POLICY_OWNER) MUST have `mfaVerified=true`; otherwise every endpoint under `/api/v1/admin/**` and every method requiring an administrative role returns **403 `COMMON_MFA_REQUIRED`** (no module-specific variant such as `BACK_OFFICE_MFA_REQUIRED`, XR-39). Enforced once in the security filter chain (`AdminMfaFilter`) and re-checked by `Actor.mfaVerified()` in back-office handlers.
2. **Method (G-XQ-14): TOTP**, mandatory for exactly those four roles; other roles do not need MFA in Phase 1. BC-01 owns enrolment (first login of a staff account) and verification.
3. Phase 1 stub mode sets the flag from the `mfa=true` part of the `X-Stub-User` header (accepted until Keycloak is connected); with Keycloak it comes from the `amr` claim (`mfa` or `otp`). The enforcement code is the same in both modes (FND-Q12 resolved). The SRS reference stays NFR-22 (FND-Q17 resolved).

### §8.5 Data protection hooks

- No personal data in events (R18) or logs (contact data is never logged; IDs only).
- Company documents and CVs are served only through `DocumentStore` signed URLs after the owning module's authorization check.
- Personal data shown to other users is masked by the owning module's query (DoD-6). What employers see of candidates and applicants follows G-XQ-33 (accepted default; MoL/PEF to confirm): BC-04 employer-facing profile read for PUBLIC + ACTIVE seekers with `fieldVisibility` applied; applications show the confirmed profile and a CV link only.
- Uploads are validated against BC-03 `uploadPolicy(purpose)` only (§7.3, G-XQ-21); oversize → 413 `COMMON_PAYLOAD_TOO_LARGE` at the transport ceiling, otherwise the BC-03 error code.
- **Account deletion** (AccountDeletion process manager in BC-04, details in `build/design/Saga_Catalog.md`): IAM disables login on #8 at once but erases contact data and acks #46 only after `identity-access.deletion-contact-grace-minutes` (default 60), so NTF can send the final confirmation on #53 from the contact snapshot it took on #8 (G-EV-06). Purging modules delete non-business records and anonymise business records (remove seeker IDs and snapshots, keep type/status/time) (G-XQ-17; accepted default, MoL/PEF to confirm).

---

## §9 Error handling and HTTP mapping

### §9.1 Result error → HTTP

`ProblemDetailsAdvice` + `ResultResponses` map every `Failure` and every unexpected exception:

| Source | HTTP | `code` |
|---|---|---|
| `ErrorKind.VALIDATION` | **400 Bad Request** | the module code |
| Bean Validation on a request DTO (`MethodArgumentNotValidException`) | 400 | `COMMON_VALIDATION_FAILED`, with `errors: [{field, code, message}]` |
| Malformed JSON / wrong type / missing body | 400 | `COMMON_MALFORMED_REQUEST` |
| `ErrorKind.UNAUTHENTICATED`, no/invalid credentials | **401 Unauthorized** | `COMMON_UNAUTHENTICATED` or module code (a request-refiner UNAUTHENTICATED failure with a non-blank module code keeps that code; otherwise `COMMON_UNAUTHENTICATED`, Q-BC01-P01) |
| `ErrorKind.FORBIDDEN`, role check failed | **403 Forbidden** | module code or `COMMON_FORBIDDEN` |
| Admin without MFA | 403 | `COMMON_MFA_REQUIRED` |
| `ErrorKind.NOT_FOUND`, unknown route | **404 Not Found** | module code or `COMMON_NOT_FOUND` |
| `ErrorKind.CONFLICT` (uniqueness, duplicate) | **409 Conflict** | module code |
| `ErrorKind.INVALID_STATE` (state machine, e.g. `JOB_POSTING_INVALID_TRANSITION`) | **409 Conflict** | module code |
| Optimistic lock failure (`OptimisticLockingFailureException`) | 409 | `COMMON_CONCURRENT_MODIFICATION` |
| Unsupported media type / method | 415 / 405 | `COMMON_UNSUPPORTED_MEDIA_TYPE` / `COMMON_METHOD_NOT_ALLOWED` |
| Payload too large (uploads) | 413 | `COMMON_PAYLOAD_TOO_LARGE` |
| `ErrorKind.RATE_LIMITED` | **429 Too Many Requests** | module code |
| `ErrorKind.UNAVAILABLE` (external port down) | **503 Service Unavailable** | module code |
| Any other exception (bug) | **500 Internal Server Error** | `COMMON_INTERNAL_ERROR`; generic message; details only in the log with `correlationId` |

A resource the actor may not even know exists (e.g. another employer's private draft) SHOULD return 404 rather than 403; each package states which.

**Statuses with no `ErrorKind` (P3-HTTP-STATUS).** A module MAY map **specific codes** to a status that has no `ErrorKind` (e.g. 410 `SIGNED_URL_EXPIRED`, 413 for module upload limits, 422 in BC-02 §12) in its **own** controller or `@RestControllerAdvice`, scoped to its controllers. The body stays `application/problem+json` with `code` and `correlationId` (§9.2). Every other code keeps the table above; no kernel change and no new `ErrorKind`.

### §9.2 Problem body

```json
{
  "type": "urn:jobsite:problem:JOB_POSTING_INVALID_TRANSITION",
  "title": "Conflict",
  "status": 409,
  "detail": "This job posting cannot be published from its current status.",
  "instance": "/api/v1/job-postings/5f0c.../publication",
  "code": "JOB_POSTING_INVALID_TRANSITION",
  "correlationId": "1b7e..."
}
```

- `detail` is user-safe text (DoD-7): resolved from `messages_{en,ar}.properties` by `code` and `Accept-Language` (`ar` or `en`, default `en`), falling back to `Error.message`. No stack traces, SQL, class names or internal IDs other than the request's own.
- Reserved kernel codes: `COMMON_VALIDATION_FAILED`, `COMMON_MALFORMED_REQUEST`, `COMMON_UNAUTHENTICATED`, `COMMON_FORBIDDEN`, `COMMON_MFA_REQUIRED`, `COMMON_NOT_FOUND`, `COMMON_CONCURRENT_MODIFICATION`, `COMMON_UNSUPPORTED_MEDIA_TYPE`, `COMMON_METHOD_NOT_ALLOWED`, `COMMON_PAYLOAD_TOO_LARGE`, `COMMON_INTERNAL_ERROR`, `COMMON_INVALID_ID`, `COMMON_INVALID_TAXONOMY_CODE`, `COMMON_UNSUPPORTED_LANGUAGE`, `COMMON_LOCALIZED_TEXT_INCOMPLETE`, `COMMON_INVALID_LOCATION`, `COMMON_INVALID_SALARY_RANGE`, `COMMON_INVALID_EXPERIENCE_RANGE`.

| ID | Behaviour |
|---|---|
| K-70 | Each `ErrorKind` maps to the status in §9.1, and the body is `application/problem+json` with `code` and `correlationId`. |
| K-71 | An unexpected exception yields 500 `COMMON_INTERNAL_ERROR` without exception text in the body. |
| K-72 | Bean Validation failures yield 400 `COMMON_VALIDATION_FAILED` listing each field. |
| K-73 | `detail` is localized by `Accept-Language: ar` when a message exists. |

---

## §10 Testing conventions

### §10.1 Where tests live (BUILD_ORCHESTRATOR §3)

| Kind | Location | Locked | Runtime | Writer |
|---|---|---|---|---|
| Kernel tests (§5, §6.1–6.3; K-47 needs the JDBC buses, so it runs in `:tests-kernel:integrationTest`) | `tests/kernel` | yes (`gate.sh lock KERNEL`) | JUnit 5; JDBC parts on Testcontainers | test-designer |
| Architecture tests (§4) | `tests/architecture` | changes need human approval | ArchUnit | architect |
| Domain/application unit tests §13.1 (`T-BCNN-U##`) | `src/modules/<m>/{domain,application}/src/test/java` | no | JUnit 5, no Spring, no I/O | builder (TDD) |
| Acceptance / application tests §13.2, §14.2 (`T-BCNN-A##`) | `tests/modules/<m>/acceptance/src/test/java` | yes | JUnit 5, no Spring, no DB; `InMemoryBus` + fakes | test-designer |
| Mutation-killing domain tests | `tests/modules/<m>/acceptance/.../*MutationTest.java` | yes | JUnit 5 | test-designer |
| Integration tests §13.3 (`T-BCNN-I##`) | `tests/modules/<m>/integration/src/test/java` | yes | `@SpringBootTest` + Testcontainers PostgreSQL (`it` profile) | test-designer |
| System / saga tests (`T-SYS-##`) | `tests/system/src/test/java` | per Phase 4 | full host + Testcontainers | integration-engineer |

### §10.2 Frameworks and style

- JUnit 5 (`@Test`, `@Nested`, `@DisplayName` with IDs, `@Tag("BC-NN")`), AssertJ for assertions, Awaitility for asynchronous outbox/inbox effects (never `Thread.sleep`).
- Given / When / Then structure, one behaviour per test.
- Time via `MutableClock`, IDs via `SequentialIdGenerator`; no reliance on wall-clock time or random order.

### §10.3 Acceptance tests (application level)

- Build the module with `<Pkg>ApplicationModule.handlers(new <Pkg>Dependencies(...))` and `InMemoryBus.of(handlerSet)`.
- Repositories and ports are replaced by **fakes** (in-memory implementations of the domain interfaces) written in the acceptance folder; published events are captured by `RecordingEventPublisher`.
- Assert only observable behaviour: the returned `Result` (value or error code), the events recorded (type and payload), and state read back through queries or the fake repository's public interface.

### §10.4 Mocking rules

- **Locked tests (`tests/**`) MUST NOT use Mockito `verify` on internals** and SHOULD NOT use Mockito at all; prefer fakes. If an external port must be stubbed, stub return values only.
- Builder unit tests may use Mockito, but SHOULD prefer fakes for repositories.

### §10.5 Integration tests

- `@SpringBootTest(classes = { KernelInfrastructureConfiguration.class, <Pkg>ModuleConfiguration.class, <Pkg>ApiConfiguration.class })`, profile `it`, `PostgresTestContainer` (singleton, `@ServiceConnection`). Upstream `contracts.api` interfaces are provided by `@TestConfiguration` stubs.
- Required in every module: Flyway migrates the schema from empty; repository round-trip of each aggregate; **outbox row written in the same transaction** as the aggregate (and absent after a failed command); **inbox dedupe** (same envelope twice → one effect); controller tests for success, 400/401/403/404/409 and problem+json `code`.
- BC-12 adds `OpenSearchTestContainer`.

### §10.6 Thresholds

| Metric | Scope | Threshold | Gate |
|---|---|---|---|
| JaCoCo line coverage | `domain` + `application` classes of the module, from all of its unit, acceptance and integration test runs | **≥ 85 %** | `gate.sh coverage BC-NN` |
| JaCoCo line coverage | `building-blocks-kernel` + `building-blocks-application` | ≥ 85 % | `gate.sh coverage KERNEL` |
| PIT mutation score | `domain` + `application` of the module | **≥ 70 %**; **≥ 80 % for BC-09, BC-11** | `gate.sh mutation BC-NN` |
| Locked tests | all files in `build/locks/tests.lock` | hashes unchanged, no `@Disabled` / `assumeTrue(false)` | `gate.sh locked` |

### §10.7 Gate commands → Gradle tasks

`<m>` = folder mapped from `BC-NN` via `build/state.json`. `scripts/gate.sh` wraps these, logs to `build/gates/`, and ends with `GATE <name> <PASS|FAIL> exit=<code>`.

| Gate | Gradle invocation (implemented by platform-engineer in 1.1) |
|---|---|
| `gate.sh build` | `./gradlew assemble spotlessCheck` (Error Prone runs inside `compileJava`) |
| `gate.sh unit [BC]` | all: `./gradlew test -x :tests-architecture:test` excluding `*-integration` and `tests-system`; per module: `./gradlew :<m>-domain:test :<m>-application:test :<m>-infrastructure:test :<m>-api:test :tests-<m>-acceptance:test` (acceptance tests run here, they need no DB, FND-Q20) |
| `gate.sh arch` | `./gradlew :tests-architecture:test` |
| `gate.sh integration [BC]` | all: every `:tests-*-integration:test` + `:tests-kernel:integrationTest`; per module: `./gradlew :tests-<m>-integration:test` |
| `gate.sh coverage [BC]` | `./gradlew moduleCoverage-<m>` (root task registered per module: `JacocoCoverageVerification` over classes of `:<m>-domain` + `:<m>-application`, execution data of the module's unit, acceptance and integration tests, rule LINE COVEREDRATIO ≥ 0.85); `moduleCoverage-building-blocks` for KERNEL |
| `gate.sh locked` | shell: `sha256sum -c build/locks/tests.lock` + grep for `@Disabled` / `assumeTrue(false)` / `@Ignore` in locked files |
| `gate.sh red BC` | `./gradlew :tests-<m>-acceptance:test :tests-<m>-integration:test --continue`, inverted; reports tests that already pass |
| `gate.sh lock BC\|KERNEL` | shell: `sha256sum` over `tests/modules/<m>/**` or `tests/kernel/**` → `build/locks/tests.lock` |
| `gate.sh mutation BC` | `./gradlew :tests-<m>-acceptance:pitest` with `targetClasses = org.jobsite.<pkg>.domain.*, org.jobsite.<pkg>.application.*`, test classpath including the unit tests of `:<m>-domain` and `:<m>-application` (FND-Q10); `mutationThreshold` 70 (80 for BC-09/BC-11) |
| `gate.sh all [BC]` | build → arch → locked → unit → integration → coverage |
| `gate.sh smoke` | shell: `curl` health + one happy path per deployed module against `docker compose` |

---

## §11 Cross-cutting Definition of Done

Adapted from the Global Definition of Done in `Vault/Stories/user-stories/README.md` for a backend modular monolith (no front-end is built by this pipeline). "Gate" = verified by a `gate.sh` command; "Review" = verified by `code-reviewer` / `architect`; "Test" = a locked test asserts it.

| # | Criterion (backend form) | SRS | Verified by |
|---|---|---|---|
| DoD-1 | Bilingual: reference data uses `LocalizedText {ar, en}` (both required); user free text is stored with its `Language`; problem `detail` is localized by `Accept-Language`; no data is lost when the language changes (language is never part of an identity) | NFR-85–87 | Test (kernel K-14, K-73; module tests where the package lists them) + Review |
| DoD-2 | WCAG 2.1 AA: the API provides what the UI needs (text alternatives for images, labels via localized texts); UI conformance is out of scope here | NFR-78–84 | Review (API shape only) |
| DoD-3 | Responsive UI: not applicable to the backend; APIs are paginated and payloads small enough for mobile clients | NFR-72, NFR-114 | Review |
| DoD-4 | Performance: standard search < 2 s, AI matching < 5 s (event → recommendation refreshed), page data < 3 s under normal load; no synchronous upstream call in the scoring loop (TD D8) | NFR-01–03 | Test (K-55; latency assertions in system tests per package) + Review; no load gate in Phase 1 (FND-Q11) |
| DoD-5 | Role-based access control on every endpoint (`@PreAuthorize` / `@PublicEndpoint`), ownership checks via `EmployerMembership`, MFA for administrative roles | FR-51, NFR-24 | Gate (`arch` R17) + Test (401/403 integration tests per endpoint) + Review |
| DoD-6 | Sensitive data: TLS at the edge (deployment), encryption at rest for DB volume and document store (deployment); no personal data in events or logs; personal data masked in queries shown to other users | NFR-29–31 | Gate (`arch` R18) + Review |
| DoD-7 | Meaningful errors, no technical details to users, graceful validation (problem+json, stable codes, localized detail) | NFR-66, NFR-68 | Test (K-70…K-73; per-endpoint error tests) |
| DoD-8 | Dates: APIs exchange ISO-8601 UTC `Instant` / `LocalDate`; local and Hijri formatting is done by the client; no server-side formatting that blocks it | NFR-88, NFR-157 | Review |
| DoD-9 | Wording (messages, notification templates, seed data) culturally appropriate, gender-sensitive, politically neutral | NFR-155–160 | Review |
| DoD-10 | Automated tests cover the story: every AC traced to a passing locked test; coverage ≥ 85 % (domain + application) exceeds the 80 % overall target; mutation score met | NFR-104 | Gate (`all`, `coverage`, `mutation`, `locked`) + trace matrix review by test-auditor |

Additional engineering DoD for every slice: `gate.sh all BC-NN` green; no open BLOCKING review finding; outbox used for every published event; every handler idempotent; no new open question left only in code (it must be in `build/questions.md`).

---

## Appendix A — Open questions

The orchestrator copies these into `build/questions.md`. BLOCKING = the named phase/slice cannot start without an answer; DEFAULTABLE = the default is used unless the human overrides it at the named gate. **Status after G0 (2026-11-30):** every question has a Resolution; none is open. The original question, type and default are kept for traceability.

| ID | Question | Type | Proposed default | Affects / gate | Resolution |
|---|---|---|---|---|---|
| FND-Q01 | Event versioning policy (= **Q-PROC-01**): additive-only or `EventNameV2`? | ~~BLOCKING (G2)~~ **RESOLVED** | §6.5: additive-only with version increment and tolerant readers; breaking change = new type `<Name>V2` published in parallel | all `contracts.events`, §6.5 | **Q-PROC-01 (§H, 2026-11-30)** — additive-only; a breaking change gets a new event type; §6.5 updated, G-XQ-08 fields are version 1. |
| FND-Q02 | "Contracts depend only on the JDK": may contracts use the JDK-only kernel packages `buildingblocks.contracts` (envelope, `IntegrationEvent`) and `buildingblocks.sharedkernel` (typed IDs, TD §3 VOs)? | DEFAULTABLE (G0) | Yes (R3); both live in `building-blocks-kernel`, which itself depends only on the JDK | R3, all contracts | **G-XQ-02** — yes, and R3 is amended to also allow exactly `buildingblocks.domain.{Result, Error, ErrorKind}`. |
| FND-Q03 | `UserAccountId` is used by `EmployerMembership` (TD §7.1), `UserAccountActivated` (#45) and `Actor` but is not in TD §3. Add it to the shared kernel? | DEFAULTABLE (G0) | Yes, `record UserAccountId(UUID value)` in `buildingblocks.sharedkernel` | §5.2, BC-01, BC-05, kernel | **G-XQ-03, G-XQ-12** — yes; `Role`, `Actor`, `ActorType`, `CurrentUser` also move to `sharedkernel`; identity equalities K-07; R25 forbids copies. |
| FND-Q04 | `SeekerDataPurged` (#46) has 7 publishers. Where is its record defined? | DEFAULTABLE (G2) | Once, in `org.jobsite.jobseekerprofile.contracts.events` (the consumer that runs the AccountDeletion process manager); each purging module publishes it with its `context` value; `aggregateType = "JobSeeker"`, `aggregateId = jobSeekerId` | BC-01/03/04/09/10/11/12/13, R16 | **G-XQ-01** — defined once in BC-04 `contracts.events`: `SeekerDataPurged(JobSeekerId, PurgeContext, Instant purgedAt)`, `enum PurgeContext {CVA, MR, JD, ACT, APP, IAM, DLS}`; publishers import it (R16, R25). |
| FND-Q05 | `SchemaOrgCompliance` is shared by JP and PI (TD §8.2). Where does it live without breaking R1/R10 or creating a contracts→contracts dependency? | DEFAULTABLE (G0) | (updated) Data records `CanonicalJobPosting`, `CanonicalLocation` in `buildingblocks.sharedkernel.schemaorg`; JP owns the compliance rules in its domain and exposes `org.jobsite.jobposting.contracts.api.JobPostingSchemaCompliance`; PI calls it via its own port + adapter; no `contracts.schema` | BC-07, BC-08 | **G-XQ-04** — API + kernel split as in the updated default (§5.2.1). |
| FND-Q06 | Retention: keep all `PUBLISHED` outbox rows as the event history (EM §1, §7.7)? Retention period for activity events (#29, #30, #37) under FR-118? | DEFAULTABLE (G0) | Keep all business events; purge activity events after a configurable `jobsite.retention.activity-days=365` | §6.2, BC-10, BC-12 | **G-XQ-16** — business events permanent; activity events/records 365 days; IAM access log `identity-access.access-log-retention-days=365` (§6.2, §7.2). |
| FND-Q07 | TD §3 says taxonomy codes are "format-validated" but gives no format. | DEFAULTABLE (G0) | Non-blank, ≤ 64 chars, `^[A-Za-z0-9][A-Za-z0-9._:/-]*$` (fits ESCO/ISCO-08 codes); BC-02 may tighten | §5.2, BC-02 | **G-XQ-23** — K-11 as proposed (trimmed, `/` allowed); BC-02 may only tighten. |
| FND-Q08 | Application layer completely Spring-free (transactions applied by `TransactionalCommandBus`, handlers built in `<Pkg>ApplicationModule`)? | DEFAULTABLE (G1) | Yes (R2, §5.6); keeps acceptance tests Spring-free and the transaction boundary uniform | R2, every module | **§G.4 (accepted at G0)** — yes, as proposed. |
| FND-Q09 | AccountDeletion `COMPLETED` → "JSP moves the seeker to `DELETED` and NTF sends the confirmation" (TD §16.1), but no event tells NTF that deletion completed (EM #8 only says "NTF → confirm"). | ~~DEFAULTABLE (Phase 2b)~~ **SUPERSEDED** | Not decided here; the architect resolves it in `build/design/Saga_Catalog.md` (no new event is invented in Foundations) | BC-04, BC-15, AccountDeletion saga | **G-EV-06** — superseded by #53 `AccountDeletionCompleted` (BC-04 → NTF) plus NTF contact snapshot on #8 and IAM grace period (§8.5); saga details in Phase 2b. |
| FND-Q10 | PIT must count kills from builder unit tests (in `:<m>-domain`/`-application`) **and** locked acceptance tests (in `:tests-<m>-acceptance`). Run PIT in the acceptance project with the unit-test outputs on its classpath? | DEFAULTABLE (G1) | Yes, as in §10.7; platform-engineer may choose another wiring if the score covers both test sets | `gate.sh mutation` | **§G.4 (accepted at G0)** — yes, as proposed. |
| FND-Q11 | DoD-4 performance targets have no automated gate in Phase 1. | DEFAULTABLE (G-wave) | Latency assertions only where a package states them (e.g. 5 s recalculation in system tests); a report-only load smoke in Phase 5 | §11 DoD-4 | **§G.4 (accepted at G0)** — as proposed. |
| FND-Q12 | MFA for admin roles in Phase 1 with a stub IdP: is a stub flag acceptable until Keycloak is connected? | DEFAULTABLE (G0) | Yes: stub header `mfa=true`; OIDC mode reads `amr`; enforcement code is the same | §8.4, BC-01, BC-14 | **G-XQ-14** — yes; method TOTP, mandatory for the four administrative roles; stub header `mfa=true` until Keycloak (§8.4). |
| FND-Q13 | PII denylist for R18 (event component names). | DEFAULTABLE (G1) | The list in R18; extendable by the human | R18 | **§G.4 (accepted at G0)** — the R18 list; plus the reviewer rule "no free text from documents" (§6.2 item 7). |
| FND-Q14 | `PARTNER` role: with CSV import in Phase 1 (Q-DOM-02), does any Phase 1 endpoint need it? | DEFAULTABLE (G0) | Role exists in the enum; no Phase 1 endpoint requires it; partner onboarding and import are admin actions | §8.1, BC-08 | **G-XQ-13** — as proposed; one user per partner holds `PARTNER` (§8.1). |
| FND-Q15 | Notification channel per event (= **Q-DOM-04 / Q-GAP-06**). | ~~BLOCKING (BC-15 channel slices)~~ **RESOLVED** | No default; `NotificationGateway.send(..., channelHint)` keeps the slot open | BC-15 | **Q-DOM-04 (§H, 2026-11-30)** — SMS only for essentials (OTP/activation, password reset, employer registration via IAM; account locked); email + in-app for everything else; weekly digest email + in-app; per-type opt-out of non-essentials (§7.3 table). |
| FND-Q16 | One database and one DB user for all schemas in Phase 1, or one DB role per module? | DEFAULTABLE (G0) | One database `jobsite`, one user; isolation by schema + R22–R24; per-module roles later | §6.4, §7 | **§G.4 (accepted at G0)** — as proposed. |
| FND-Q17 | The MFA rule is cited as NFR-22 (from the orchestrator brief); it is not referenced in TD or EM. Confirm the SRS reference. | DEFAULTABLE (G0) | Keep NFR-22 as cited | §8.4 | **G-XQ-14** — keep NFR-22. |
| FND-Q18 | The template states `Error(code, message)`; Foundations adds a third component `ErrorKind` so the HTTP status is not guessed from the code. | DEFAULTABLE (G0) | `Error(code, message, kind)` with factories (`Error.invalidState(code, msg)`, …); packages give code + HTTP status | §5.3, §9 | **§G.4 + G-XQ-02** — `Error` has three fields `code`, `message`, `kind`; usable in `contracts.api`. |
| FND-Q19 | `src/building-blocks` is split into 4 Gradle subprojects (`kernel`, `application`, `infrastructure`, `testing`) instead of the single folder in the skeleton. | DEFAULTABLE (G0) | Yes (§1.2), so that domain and contracts can depend on a JDK-only kernel | §1.2, step 1.1 | **§G.4 (accepted at G0)** — as proposed. |
| FND-Q20 | Locked acceptance tests run in `gate.sh unit` (they need no DB) rather than in a separate gate. | DEFAULTABLE (G1) | Yes (§10.7) | `gate.sh unit`, `all` | **§G.4 (accepted at G0)** — as proposed. |

Legal confirmations that stay "accepted default; MoL/PEF to confirm" and touch Foundations text: G-XQ-17 (purge = delete vs anonymise, §8.5), G-XQ-33 (personal data shown to employers, §8.5). G-HQ-05 does not touch Foundations.

## Appendix C — Revision notes for the orchestrator

New cross-module consequences of this revision. Foundations does not fix other packages; each item names who must act.

| # | Note | Affects |
|---|---|---|
| C-1 | `Role`, `Actor`, `ActorType`, `CurrentUser` **moved** from `org.jobsite.buildingblocks.application` to `org.jobsite.buildingblocks.sharedkernel` (G-XQ-03; needed so that `contracts.api`, e.g. BC-01 `grantEmployerRole(UserAccountId, Role)`, may use `Role` under R3). Packages that cite the old package name must update imports; `MessageContext` stays in `buildingblocks.application`. | all packages citing `Actor`/`Role`, especially BC-01, BC-05, BC-14; test-designer (Phase 1.3) |
| C-2 | New ArchUnit rule **R25** (no copies of `UserAccountId`, `Role`, `Actor`, `CurrentUser`, `AuthenticatedUser`, `Page`, `CanonicalJobPosting`, `CanonicalLocation` outside the kernel; `SeekerDataPurged`/`PurgeContext` only in BC-04 contracts; no `contracts.schema` / `contracts.event` packages). Any package that still defines one of these fails `gate.sh arch`. | BC-01, 03, 07, 08, 10, 12 revisions; architect Phase 1.2 |
| C-3 | New kernel behaviours K-07 (identity equalities), K-08 (schemaorg records), K-32 (`Page`), K-47 (nested send/ask). K-47 needs the JDBC buses and therefore a Testcontainers kernel integration test. | test-designer Phase 1.3; platform-engineer (TransactionalCommandBus propagation) |
| C-4 | `JobSeekerId.forUserAccount` / `AdminId.forUserAccount` are the only sanctioned conversions (G-XQ-12). Packages that wrote `new JobSeekerId(actor.userAccountId().value())` should use the factory (same result). | BC-04, BC-09, BC-11, BC-12, BC-13, BC-14 (cosmetic) |
| C-5 | Q-DOM-04 makes every email/in-app type opt-out-able (only the SMS essentials are mandatory). That literally includes the deletion confirmations (#8 "request received", #53) and service notices such as #28 / #50. Foundations does not narrow this; if BC-15 wants these to be non-opt-out, it is a new question for the human. #24 stays un-notified (G-XQ-09). BC-15 owns the final mapping. | BC-15, orchestrator |
| C-6 | The headless CMS is not in `docker-compose.yml`; Phase 1 runs on `StubContentReader` fixtures. If BC-06's revision requires a live CMS for its integration tests, a `cms` compose service must be added by platform-engineer. | BC-06, platform-engineer |
| C-7 | (G2) **Q-SAGA-02 not yet reflected in §6.3 item 8.** The dead-letter tool (`/actuator/inbox` list and replay) is enabled in **all** profiles: ADMIN with MFA, management port only (not public), every replay logged with the admin ID. §6.3 item 8 and `InboxEndpoint` still say `local`/`docker` only. The G2 errata brief limited this revision to §2.3 and §6.5. The AccountDeletion runbook (BC-04 §5.2) and partner imports depend on the replay. **Closed (G2 errata):** §6.3 item 8 updated as built (Q-SAGA-02-impl). | Orchestrator / architect (next Foundations revision), platform-engineer |
