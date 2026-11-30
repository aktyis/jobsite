# US-40: Job expiration and renewal

| Field | Value |
|---|---|
| **Epic** | E7: Job Posting Management |
| **Role** | Employer |
| **Priority** | Must |
| **Phase** | 1 |
| **Bounded Context** | Job Posting |
| **SRS Reference** | FR-55 (auto-close), FR-58 |
| **Status** | Draft |

## User Story

**As an** Employer, **I want** jobs to expire automatically at the deadline and be easy to renew **so that** listings stay current.

## Acceptance Criteria

1. **Given** auto-close is on, **when** the deadline passes, **then** the job status becomes **Expired** and it disappears from search and recommendations.
2. I am notified when a job expires, with a *Renew* option.
3. **When** I renew, **then** I set a new deadline and the job becomes **Active** again.

## Definition of Done

This story also has to meet the [Global Definition of Done](README.md#global-definition-of-done): Arabic (RTL) + English, WCAG 2.1 AA, responsive, performance targets, RBAC, encryption, error handling, Hijri dates, culturally appropriate wording, automated tests.
