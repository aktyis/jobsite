# US-46: Set minimum qualification thresholds

| Field | Value |
|---|---|
| **Epic** | E8: Candidate Matching for Employers |
| **Role** | Employer |
| **Priority** | Must |
| **Phase** | 1 |
| **Bounded Context** | Matching & Recommendation |
| **SRS Reference** | FR-92 |
| **Status** | Draft |

## User Story

**As an** Employer, **I want** to set minimum qualifications for a job **so that** candidates below them are filtered out automatically.

## Acceptance Criteria

1. For each job, I can set minimums (e.g. education level, years of experience, required skills).
2. Candidates who don't meet them are excluded from my recommendations and shortlist.
3. The threshold applies only to my job and does not change the platform-wide threshold.

## Definition of Done

This story also has to meet the [Global Definition of Done](README.md#global-definition-of-done): Arabic (RTL) + English, WCAG 2.1 AA, responsive, performance targets, RBAC, encryption, error handling, Hijri dates, culturally appropriate wording, automated tests.
