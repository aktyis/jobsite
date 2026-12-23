# US-66: Access logs for security monitoring

| Field | Value |
|---|---|
| **Epic** | E11: Authentication & Account Security |
| **Role** | Administrator |
| **Priority** | Must |
| **Phase** | 1 |
| **Bounded Context** | Identity & Access |
| **SRS Reference** | FR-53, NFR-25, NFR-43 |
| **Status** | Draft |

## User Story

**As an** Administrator, **I want** detailed access logs **so that** suspicious activity can be detected and investigated.

## Acceptance Criteria

1. Every login, logout, failed login, lockout and permission denial is logged with the time, user and source.
2. Logs are searchable by authorized administrators and cannot be changed.
3. Passwords and OTP codes never appear in the logs.

## Definition of Done

This story also has to meet the [Global Definition of Done](README.md#global-definition-of-done): Arabic (RTL) + English, WCAG 2.1 AA, responsive, performance targets, RBAC, encryption, error handling, Hijri dates, culturally appropriate wording, automated tests.
