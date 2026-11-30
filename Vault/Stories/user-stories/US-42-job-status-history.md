# US-42: Job status history

| Field | Value |
|---|---|
| **Epic** | E7: Job Posting Management |
| **Role** | Employer or Administrator |
| **Priority** | Must |
| **Phase** | 1 |
| **Bounded Context** | Job Posting |
| **SRS Reference** | FR-69 |
| **Status** | Draft |

## User Story

**As an** Employer or Administrator, **I want** to see the history of a job's status changes **so that** changes can be audited and reported.

## Acceptance Criteria

1. Each status change records: old status, new status, date/time, and who made it (employer, system or administrator).
2. The history is read-only and visible on the job's detail page (employer view) and in the admin panel.

## Definition of Done

This story also has to meet the [Global Definition of Done](README.md#global-definition-of-done): Arabic (RTL) + English, WCAG 2.1 AA, responsive, performance targets, RBAC, encryption, error handling, Hijri dates, culturally appropriate wording, automated tests.
