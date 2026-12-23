# US-24: Save searches and get alerts for new jobs

| Field | Value |
|---|---|
| **Epic** | E4: Job Search & Discovery |
| **Role** | Job Seeker |
| **Priority** | Must |
| **Phase** | 1 |
| **Bounded Context** | Job Discovery, Notification |
| **SRS Reference** | FR-65, FR-66 |
| **Status** | Draft |

## User Story

**As a** Job Seeker, **I want** to save my search filters and be notified when new matching jobs appear **so that** I don't miss opportunities.

## Acceptance Criteria

1. I can save the current search (keywords + filters) with a name.
2. I can turn alerts on or off for each saved search and choose immediate or digest delivery.
3. **When** a newly published job matches a saved search with alerts on, **then** I receive a notification (`SavedSearchMatched`).
4. I can edit or delete saved searches.

## Definition of Done

This story also has to meet the [Global Definition of Done](README.md#global-definition-of-done): Arabic (RTL) + English, WCAG 2.1 AA, responsive, performance targets, RBAC, encryption, error handling, Hijri dates, culturally appropriate wording, automated tests.
