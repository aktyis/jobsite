# US-64: Session timeout

| Field | Value |
|---|---|
| **Epic** | E11: Authentication & Account Security |
| **Role** | registered user |
| **Priority** | Must |
| **Phase** | 1 |
| **Bounded Context** | Identity & Access |
| **SRS Reference** | FR-52, NFR-27 |
| **Status** | Draft |

## User Story

**As a** registered user, **I want** my session to end after a period of inactivity **so that** no one else can use my account on a shared device.

## Acceptance Criteria

1. My session expires after the configured inactivity timeout.
2. I see a warning shortly before the timeout and can extend my session.
3. Unsaved form data is kept where possible after I log in again.

## Definition of Done

This story also has to meet the [Global Definition of Done](README.md#global-definition-of-done): Arabic (RTL) + English, WCAG 2.1 AA, responsive, performance targets, RBAC, encryption, error handling, Hijri dates, culturally appropriate wording, automated tests.
