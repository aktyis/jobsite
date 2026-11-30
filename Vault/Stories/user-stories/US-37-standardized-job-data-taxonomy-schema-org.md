# US-37: Standardized job data (taxonomy + Schema.org)

| Field | Value |
|---|---|
| **Epic** | E7: Job Posting Management |
| **Role** | Employer |
| **Priority** | Must |
| **Phase** | 1 |
| **Bounded Context** | Job Posting, Skills & Occupation Taxonomy |
| **SRS Reference** | FR-56 |
| **Status** | Draft |

## User Story

**As an** Employer, **I want** to choose categories, skills and qualifications from standard lists **so that** my job is matched accurately with the right candidates.

## Acceptance Criteria

1. Job category, skills and qualifications are selected from the standardized taxonomy, with Arabic and English search.
2. Every published job conforms to the **Schema.org JobPosting** structure. Non-conforming data blocks publishing and shows a clear message.
3. Public job pages include Schema.org JobPosting structured data.

## Definition of Done

This story also has to meet the [Global Definition of Done](README.md#global-definition-of-done): Arabic (RTL) + English, WCAG 2.1 AA, responsive, performance targets, RBAC, encryption, error handling, Hijri dates, culturally appropriate wording, automated tests.
