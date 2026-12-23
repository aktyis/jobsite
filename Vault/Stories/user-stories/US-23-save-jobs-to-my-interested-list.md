# US-23: Save jobs to my Interested List

| Field | Value |
|---|---|
| **Epic** | E4: Job Search & Discovery |
| **Role** | Job Seeker |
| **Priority** | Must |
| **Phase** | 1 |
| **Bounded Context** | Job Discovery |
| **SRS Reference** | FR-64, FR-66 |
| **Status** | Draft |

## User Story

**As a** Job Seeker, **I want** to save jobs with a heart button **so that** I can come back to them later.

## Acceptance Criteria

1. **When** I click the heart on a job, **then** it is added to my **Interested List**. Clicking again removes it.
2. My Interested List is available from my dashboard, and expired jobs are clearly marked.
3. Saving a job is recorded as a behavior signal for recommendations (`JobSaved`).

## Definition of Done

This story also has to meet the [Global Definition of Done](README.md#global-definition-of-done): Arabic (RTL) + English, WCAG 2.1 AA, responsive, performance targets, RBAC, encryption, error handling, Hijri dates, culturally appropriate wording, automated tests.
