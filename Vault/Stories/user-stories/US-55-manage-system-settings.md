# US-55: Manage system settings

| Field | Value |
|---|---|
| **Epic** | E10: Administration & Moderation |
| **Role** | Administrator |
| **Priority** | Must |
| **Phase** | 1 |
| **Bounded Context** | Back-Office & Moderation |
| **SRS Reference** | FR-42, NFR-103 |
| **Status** | Draft |

## User Story

**As an** Administrator, **I want** to define and update system settings **so that** the platform can be configured without code changes.

## Acceptance Criteria

1. I can view and update configurable settings (e.g. session timeout, OTP expiry, notification limits).
2. Changes take effect without a code deployment.
3. Every change is audited, showing the old and new values.

## Definition of Done

This story also has to meet the [Global Definition of Done](README.md#global-definition-of-done): Arabic (RTL) + English, WCAG 2.1 AA, responsive, performance targets, RBAC, encryption, error handling, Hijri dates, culturally appropriate wording, automated tests.
