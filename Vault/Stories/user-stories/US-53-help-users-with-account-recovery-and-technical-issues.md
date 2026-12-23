# US-53: Help users with account recovery and technical issues

| Field | Value |
|---|---|
| **Epic** | E10: Administration & Moderation |
| **Role** | Administrator |
| **Priority** | Must |
| **Phase** | 1 |
| **Bounded Context** | Back-Office & Moderation, Identity & Access |
| **SRS Reference** | FR-40 |
| **Status** | Draft |

## User Story

**As an** Administrator, **I want** tools to help users recover their accounts and solve technical issues **so that** users aren't locked out.

## Acceptance Criteria

1. I can trigger a password reset or account unlock for a verified user.
2. I can view a user's recent login and lockout history to diagnose issues.
3. Every recovery action is recorded in the audit log.

## Definition of Done

This story also has to meet the [Global Definition of Done](README.md#global-definition-of-done): Arabic (RTL) + English, WCAG 2.1 AA, responsive, performance targets, RBAC, encryption, error handling, Hijri dates, culturally appropriate wording, automated tests.
