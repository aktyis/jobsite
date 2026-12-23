# US-39: Edit a job, extend the deadline, set visibility

| Field | Value |
|---|---|
| **Epic** | E7: Job Posting Management |
| **Role** | Employer |
| **Priority** | Must |
| **Phase** | 1 |
| **Bounded Context** | Job Posting |
| **SRS Reference** | FR-57 |
| **Status** | Draft |

## User Story

**As an** Employer, **I want** to edit job details, extend the application deadline and set visibility **so that** I can adjust my posting as needs change.

## Acceptance Criteria

1. I can edit job details of my own postings only. Other employers' postings are never editable by me.
2. I can extend the application deadline, and the new deadline appears on the listing right away.
3. I can set visibility to **public**, **private** or **targeted**.
4. **When** I edit a published job, **then** it is re-analyzed and matches are recalculated (`JobUpdated`).

## Definition of Done

This story also has to meet the [Global Definition of Done](README.md#global-definition-of-done): Arabic (RTL) + English, WCAG 2.1 AA, responsive, performance targets, RBAC, encryption, error handling, Hijri dates, culturally appropriate wording, automated tests.
