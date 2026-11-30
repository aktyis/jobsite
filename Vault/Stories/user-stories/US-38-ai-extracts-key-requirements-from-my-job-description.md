# US-38: AI extracts key requirements from my job description

| Field | Value |
|---|---|
| **Epic** | E7: Job Posting Management |
| **Role** | Employer |
| **Priority** | Must |
| **Phase** | 1 |
| **Bounded Context** | CV & Job Posting Analysis |
| **SRS Reference** | FR-73, FR-74 |
| **Status** | Draft |

## User Story

**As an** Employer, **I want** the system to analyze my job description and identify required skills, experience level and category **so that** matching works even if I describe the job in free text.

## Acceptance Criteria

1. **When** I publish or update a job, **then** the description is analyzed for required skills, experience level and job category.
2. Extracted skills are mapped to the standardized taxonomy and used in matching.
3. Works for Arabic and English job descriptions.

## Definition of Done

This story also has to meet the [Global Definition of Done](README.md#global-definition-of-done): Arabic (RTL) + English, WCAG 2.1 AA, responsive, performance targets, RBAC, encryption, error handling, Hijri dates, culturally appropriate wording, automated tests.
