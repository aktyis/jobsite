# US-13: Edit my profile at any time

| Field | Value |
|---|---|
| **Epic** | E3: Job Seeker Profile Management |
| **Role** | Job Seeker |
| **Priority** | Must |
| **Phase** | 1 |
| **Bounded Context** | Job Seeker Profile |
| **SRS Reference** | FR-07 |
| **Status** | Draft |

## User Story

**As a** Job Seeker, **I want** to edit and update my profile at any time **so that** it always reflects my current situation.

## Acceptance Criteria

1. I can edit every section of my profile from my dashboard.
2. **When** I save changes, **then** they are visible right away and my matches are recalculated (`ProfileUpdated` event).
3. Validation errors are shown next to the field, in my selected language.

## Definition of Done

This story also has to meet the [Global Definition of Done](README.md#global-definition-of-done): Arabic (RTL) + English, WCAG 2.1 AA, responsive, performance targets, RBAC, encryption, error handling, Hijri dates, culturally appropriate wording, automated tests.
