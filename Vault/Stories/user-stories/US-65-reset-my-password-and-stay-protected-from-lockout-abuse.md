# US-65: Reset my password and stay protected from lockout abuse

| Field | Value |
|---|---|
| **Epic** | E11: Authentication & Account Security |
| **Role** | registered user |
| **Priority** | Must |
| **Phase** | 1 |
| **Bounded Context** | Identity & Access |
| **SRS Reference** | FR-156, NFR-26 |
| **Status** | Draft |

## User Story

**As a** registered user, **I want** to reset my password by SMS, and **as the account owner I want** my account locked after repeated failed logins **so that** I can recover access and my account is protected.

## Acceptance Criteria

1. I can request a password reset and receive an SMS code at my registered mobile number.
2. The code expires after a set time and can be used only once.
3. After the configured number of failed login attempts, my account is locked temporarily and I am notified.
4. The response does not reveal whether an account exists for a given email or mobile number.

## Definition of Done

This story also has to meet the [Global Definition of Done](README.md#global-definition-of-done): Arabic (RTL) + English, WCAG 2.1 AA, responsive, performance targets, RBAC, encryption, error handling, Hijri dates, culturally appropriate wording, automated tests.
