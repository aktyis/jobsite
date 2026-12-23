# US-31: Manual verification by an MoL officer

| Field | Value |
|---|---|
| **Epic** | E6: Employer Registration & Verification |
| **Role** | Verification Officer |
| **Priority** | Must |
| **Phase** | 1 |
| **Bounded Context** | Employer, Back-Office & Moderation |
| **SRS Reference** | FR-16, FR-40 |
| **Status** | Draft |

## User Story

**As a** Verification Officer, **I want** to review employers whose automatic verification failed and approve or reject them **so that** genuine companies are not blocked.

## Acceptance Criteria

1. I see a **queue of pending employer registrations**, with submitted details and documents.
2. I can approve, reject (with a reason), or mark as "contacted" after direct contact with the company.
3. **When** I approve, **then** the employer becomes Verified and is notified. **When** I reject, **then** the employer is notified with the reason.
4. Every decision is recorded in the admin audit log (FR-41).

## Definition of Done

This story also has to meet the [Global Definition of Done](README.md#global-definition-of-done): Arabic (RTL) + English, WCAG 2.1 AA, responsive, performance targets, RBAC, encryption, error handling, Hijri dates, culturally appropriate wording, automated tests.
