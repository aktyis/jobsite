# US-62: Log in securely

| Field | Value |
|---|---|
| **Epic** | E11: Authentication & Account Security |
| **Role** | registered user |
| **Priority** | Must |
| **Phase** | 1 |
| **Bounded Context** | Identity & Access |
| **SRS Reference** | FR-49, NFR-22, NFR-28 |
| **Status** | Draft |

## User Story

**As a** registered user, **I want** to log in with my username and password, with email verification and an optional second factor **so that** my account is secure.

## Acceptance Criteria

1. I can log in with my username (email or mobile) and password.
2. My email address must be verified through a link before email-based features are used.
3. I can turn on multi-factor authentication (MFA). For **administrators, MFA is mandatory** (NFR-22).
4. Login supports OAuth 2.0 / OpenID Connect standards (NFR-28).

## Definition of Done

This story also has to meet the [Global Definition of Done](README.md#global-definition-of-done): Arabic (RTL) + English, WCAG 2.1 AA, responsive, performance targets, RBAC, encryption, error handling, Hijri dates, culturally appropriate wording, automated tests.
