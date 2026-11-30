# US-70: Essential SMS notifications with opt-in

| Field | Value |
|---|---|
| **Epic** | E12: Notifications |
| **Role** | registered user |
| **Priority** | Must |
| **Phase** | 1 |
| **Bounded Context** | Notification |
| **SRS Reference** | FR-156, FR-157, FR-158, FR-160 |
| **Status** | Draft |

## User Story

**As a** registered user, **I want** SMS only for essential, time-sensitive messages and only if I opt in **so that** I'm not spammed.

## Acceptance Criteria

1. Essential SMS (registration code, employer registration, password reset) are always sent to verify identity (FR-156).
2. Other SMS are sent only if I have opted in and confirmed my mobile number (FR-157).
3. SMS is limited to essential communications (FR-158).
4. SMS content and sending follow telecom regulations (e.g. sender ID, opt-out) (FR-160).

## Definition of Done

This story also has to meet the [Global Definition of Done](README.md#global-definition-of-done): Arabic (RTL) + English, WCAG 2.1 AA, responsive, performance targets, RBAC, encryption, error handling, Hijri dates, culturally appropriate wording, automated tests.
