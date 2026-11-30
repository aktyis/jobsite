# US-43: Ranked candidate recommendations per job

| Field | Value |
|---|---|
| **Epic** | E8: Candidate Matching for Employers |
| **Role** | Employer |
| **Priority** | Must |
| **Phase** | 1 |
| **Bounded Context** | Matching & Recommendation |
| **SRS Reference** | FR-70–71, FR-77, FR-86, FR-90–91 |
| **Status** | Draft |

## User Story

**As an** Employer, **I want** to see job seekers ranked by how well they match my job **so that** I can find the best candidates quickly.

## Acceptance Criteria

1. For each of my active jobs, I see a ranked list of **Candidates** with their match percentage (two-way matching, FR-77).
2. The ranking uses the same criteria as job seeker matching (skills, education, training, location, experience, salary) (FR-71).
3. Only candidates at or above the platform's minimum match threshold are shown (FR-75).
4. Candidates with private profiles are never shown (FR-94).

## Definition of Done

This story also has to meet the [Global Definition of Done](README.md#global-definition-of-done): Arabic (RTL) + English, WCAG 2.1 AA, responsive, performance targets, RBAC, encryption, error handling, Hijri dates, culturally appropriate wording, automated tests.
