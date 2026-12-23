# US-16: Deactivate or delete my account

| Field | Value |
|---|---|
| **Epic** | E3: Job Seeker Profile Management |
| **Role** | Job Seeker |
| **Priority** | Must |
| **Phase** | 1 |
| **Bounded Context** | Job Seeker Profile |
| **SRS Reference** | FR-10, NFR-33, NFR-37 |
| **Status** | Draft |

## User Story

**As a** Job Seeker, **I want** to deactivate or request deletion of my account **so that** I control my personal data.

## Acceptance Criteria

1. I can request **deactivation** (reversible) or **deletion** (permanent) from my account settings, after confirming my choice.
2. **When** I deactivate, **then** I am hidden from all employer views and can reactivate by logging in.
3. **When** deletion is confirmed, **then** my personal data is removed or anonymized in every context that holds it (profile, parsed CV, matches, shortlists, talent pools, activity logs). I receive a confirmation.
4. I can export my data before deletion (NFR-37).

## Definition of Done

This story also has to meet the [Global Definition of Done](README.md#global-definition-of-done): Arabic (RTL) + English, WCAG 2.1 AA, responsive, performance targets, RBAC, encryption, error handling, Hijri dates, culturally appropriate wording, automated tests.
