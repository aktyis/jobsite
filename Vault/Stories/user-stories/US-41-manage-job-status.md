# US-41: Manage job status

| Field | Value |
|---|---|
| **Epic** | E7: Job Posting Management |
| **Role** | Employer |
| **Priority** | Must |
| **Phase** | 1 |
| **Bounded Context** | Job Posting |
| **SRS Reference** | FR-67, FR-68 |
| **Status** | Draft |

## User Story

**As an** Employer, **I want** to change my job's status (draft, active, paused, expired, archived) **so that** I control when it is visible.

## Acceptance Criteria

1. Supported statuses: **Draft, Active, Paused, Expired, Archived**, plus **Suspended**, which only an administrator can set or lift (decision Q-DOM-03, 2026-11-28).
2. Only valid transitions are allowed (e.g. Draft → Active, Active ⇄ Paused, Active → Expired, any → Archived). Invalid transitions are blocked with a message.
3. Paused, expired, archived and suspended jobs are hidden from search and recommendations.
4. An employer cannot resume or edit a **Suspended** job. Only moderation can reinstate it (US-57).

## Definition of Done

This story also has to meet the [Global Definition of Done](README.md#global-definition-of-done): Arabic (RTL) + English, WCAG 2.1 AA, responsive, performance targets, RBAC, encryption, error handling, Hijri dates, culturally appropriate wording, automated tests.
