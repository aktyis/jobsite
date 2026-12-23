# US-06: Activate my account with a mobile code

| Field | Value |
|---|---|
| **Epic** | E2: Job Seeker Registration & Onboarding |
| **Role** | Job Seeker |
| **Priority** | Must |
| **Phase** | 1 |
| **Bounded Context** | Identity & Access |
| **SRS Reference** | FR-02, FR-156 |
| **Status** | Draft |

## User Story

**As a** Job Seeker, **I want** to activate my account using a code sent to my mobile **so that** the platform knows my number is real.

## Acceptance Criteria

1. **When** I register, **then** I receive a welcome SMS with an activation code.
2. **When** I enter the correct code before it expires, **then** my account is activated and I continue to onboarding.
3. **When** I enter a wrong or expired code, **then** I see an error and can request a new code. Resends are rate-limited.
4. Until I activate, I cannot log in to the job seeker dashboard.

## Definition of Done

This story also has to meet the [Global Definition of Done](README.md#global-definition-of-done): Arabic (RTL) + English, WCAG 2.1 AA, responsive, performance targets, RBAC, encryption, error handling, Hijri dates, culturally appropriate wording, automated tests.
