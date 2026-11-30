# Package Revision Brief (Phase 0b batch 4, 2026-11-30)

> Shared brief for every agent revising a draft package after gate G0 decisions. Written by the orchestrator.

## Inputs (read all that apply to your package)

1. `build/reviews/P0b.cross-read.arch.md`: the **"Package revision list"** entry for your package (mandatory changes), plus every finding XR-## it references (findings table and §1–§6).
2. `build/questions.md` **§G** (consolidated questions with defaults) and **§H** (G0 answers of 2026-11-30). **All §G defaults are accepted**, G-EV-01…06 are accepted, G-EV-07 = US-61 deferred, Q-PROC-01 = additive-only, Q-DOM-04 = SMS for essentials only (see §H).
3. `Vault/Stories/Event-Map-Phase1.md`: **re-synced on 2026-11-30**. New events #48–#53, corrected subscribers (#22 → MR, #39 → IAM + CVA, #37 triggers, #7/#9 JD reactions), payload fixes (#10 IDs and counts only, #34 `organizationName`, #43 `userAccountId`), and new sync calls in §6.
4. `build/design/packages/00-Shared-Foundations.md` (being revised in parallel by the architect; the decisions it must reflect are listed below, so apply them in your package without waiting).
5. `build/design/packages/_PACKAGE_TEMPLATE.md` (structure and conventions: unchanged).

## Foundations-level decisions every package must follow

- **R3 amended (G-XQ-02):** `contracts.api` may return `buildingblocks.domain.{Result, Error, ErrorKind}`. `Error` has three fields: `code`, `message`, `kind`.
- **Kernel identity (G-XQ-03, G-XQ-12):** `UserAccountId`, `Role`, `CurrentUser` live in `sharedkernel`. No module redefines them. Use `CurrentUser.actor()`. `JobSeekerId.value = UserAccountId.value`; `AdminId.value = UserAccountId.value`; `EmployerId` is separate (linked by `EmployerMembership`). Controllers do not call IAM directly (R10).
- **`SeekerDataPurged` #46 (G-XQ-01):** defined **once**, in BC-04 `contracts.events`: `SeekerDataPurged(JobSeekerId jobSeekerId, PurgeContext context, Instant purgedAt)` with `enum PurgeContext {CVA, MR, JD, ACT, APP, IAM, DLS}`. The 7 publishers import it; they keep no copies.
- **Schema.org Published Language (G-XQ-04):** `CanonicalJobPosting` and `CanonicalLocation` live in `buildingblocks.sharedkernel.schemaorg`. BC-07 exposes `JobPostingSchemaCompliance` in `contracts.api`. No contracts→contracts dependency.
- **Multi-aggregate transactions (G-XQ-19)** are allowed only where the package names the exception (taxonomy release publish, CVA purge, MR recalculation chunks ≤ 200, MR purge).
- **Nested cross-module calls (G-XQ-20, kernel rule K-47):** a nested `send` runs in a new transaction (REQUIRES_NEW); a nested `ask` joins read-only.
- **Event versioning:** additive-only (Q-PROC-01). G-XQ-08 extra payload fields are **version 1** fields.
- **System setting keys (G-XQ-15)** start with the module folder (`identity-access.*`, `cv-job-analysis.*`).

## What to change in your package

1. Apply every item of your package's entry in the "Package revision list" and the relevant §G / §H decisions.
2. **Add new events where you publish or consume them**:
   - #48 `JobSeekerReactivated` (pub BC-04; sub MR, JD, NTF, ACT)
   - #49 `EmployerVerificationRejected` (pub BC-05; sub NTF)
   - #50 `EmployerVerificationRevoked` (pub BC-05; sub JD, NTF; BC-14 adds the `RevokeEmployerVerification` command)
   - #51 `EmployerReactivated` (pub BC-05; sub MR, NTF)
   - #52 `CandidateSearchPerformed` (pub BC-11; sub ACT)
   - #53 `AccountDeletionCompleted` (pub BC-04; sub NTF; IAM grace period `identity-access.deletion-contact-grace-minutes` = 60)

   Add them in §8, §9, §10, §13 and §14 as needed. This includes the commands, ACs and tests that were blocked before (e.g. AC-BC11-31).
3. **Appendix A:** keep every question, but add a column or line **"Resolution: <decision ID> — <one line>"**. Remove nothing. Only questions that are truly still open stay open (expected: none BLOCKING, except legal confirmations G-XQ-17, G-XQ-33, G-HQ-05, which stay "accepted default; MoL/PEF to confirm").
4. **Appendix B:** update traceability for newly covered ACs. US-61 ACs become "deferred (G-EV-07)".
5. Keep all section numbers. Change the header **Status** to `REVISED DRAFT (G0 decisions applied, 2026-11-30)`. Add a short **"Revision log"** right under the header table: bullet list of what changed, citing XR / G / H IDs.
6. Edit **only your own package file(s)**. Do not edit `Vault/`, `build/questions.md`, `state.json`, the review or other packages. If you find a new cross-module conflict, write it in a final subsection **"Appendix C: Revision notes for the orchestrator"** of your package. Do not fix other packages.

## Return
≤ 200 words: files revised, number of revision-list items applied, new ACs/tests added, anything you could not resolve (Appendix C items).
