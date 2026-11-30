# US-29: Activate my employer account with a one-time password

| Field | Value |
|---|---|
| **Epic** | E6: Employer Registration & Verification |
| **Role** | Employer |
| **Priority** | Must |
| **Phase** | 1 |
| **Bounded Context** | Employer, Identity & Access |
| **SRS Reference** | FR-14, FR-156 |
| **Status** | Draft |

## User Story

**As an** Employer, **I want** to activate my account with a one-time password (OTP) sent to my mobile **so that** my account is secured.

## Acceptance Criteria

1. **When** I register, **then** an OTP is sent by SMS to the registered mobile number.
2. A correct OTP entered before it expires activates the account. A wrong or expired OTP shows an error and lets me resend (rate-limited).
3. **When** my account is activated, **then** automatic verification starts (US-30).

## Definition of Done

This story also has to meet the [Global Definition of Done](README.md#global-definition-of-done): Arabic (RTL) + English, WCAG 2.1 AA, responsive, performance targets, RBAC, encryption, error handling, Hijri dates, culturally appropriate wording, automated tests.
