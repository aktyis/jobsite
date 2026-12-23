# US-47: Search the candidate database

| Field | Value |
|---|---|
| **Epic** | E8: Candidate Matching for Employers |
| **Role** | Employer |
| **Priority** | Must |
| **Phase** | 1 |
| **Bounded Context** | Matching & Recommendation |
| **SRS Reference** | FR-93, FR-94 |
| **Status** | Draft |

## User Story

**As an** Employer, **I want** to search candidates with advanced filters **so that** I can find people beyond the automatic recommendations.

## Acceptance Criteria

1. I can filter candidates by skills, education, training, experience, location and availability.
2. Only candidates with public profiles appear (FR-94).
3. Contact details are hidden unless the candidate's settings allow showing them.
4. Candidate searches are recorded as employer activity (FR-117).

## Definition of Done

This story also has to meet the [Global Definition of Done](README.md#global-definition-of-done): Arabic (RTL) + English, WCAG 2.1 AA, responsive, performance targets, RBAC, encryption, error handling, Hijri dates, culturally appropriate wording, automated tests.
