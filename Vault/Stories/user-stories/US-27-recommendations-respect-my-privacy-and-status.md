# US-27: Recommendations respect my privacy and status

| Field | Value |
|---|---|
| **Epic** | E5: Job Recommendations (Job Seeker side) |
| **Role** | Job Seeker |
| **Priority** | Must |
| **Phase** | 1 |
| **Bounded Context** | Matching & Recommendation |
| **SRS Reference** | FR-10, FR-94, NFR-39 |
| **Status** | Draft |

## User Story

**As a** Job Seeker, **I want** the matching to use only data I have allowed and to stop when I deactivate **so that** I stay in control.

## Acceptance Criteria

1. **Given** I have deactivated or deleted my account, **then** I receive no recommendations and appear in no employer lists.
2. Optional fields I left empty (e.g. recent salary) are never guessed or inferred.
3. Gender is not used to lower a match score unless the job posting has a legally valid gender requirement (NFR-158).
4. My activity (views, saves, applications) is used for behavior-based recommendations **only if I opt in**. The default is off, and I can change it any time in my settings (decision Q-GAP-08, 2026-11-28).

## Definition of Done

This story also has to meet the [Global Definition of Done](README.md#global-definition-of-done): Arabic (RTL) + English, WCAG 2.1 AA, responsive, performance targets, RBAC, encryption, error handling, Hijri dates, culturally appropriate wording, automated tests.
