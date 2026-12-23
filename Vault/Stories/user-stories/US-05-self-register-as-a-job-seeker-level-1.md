# US-05: Self-register as a job seeker (Level 1)

| Field | Value |
|---|---|
| **Epic** | E2: Job Seeker Registration & Onboarding |
| **Role** | Job Seeker |
| **Priority** | Must |
| **Phase** | 1 |
| **Bounded Context** | Job Seeker Profile, Identity & Access |
| **SRS Reference** | FR-01, FR-03 (Level 1) |
| **Status** | Draft |

## User Story

**As a** Job Seeker, **I want** to register myself with basic details **so that** I can start using the platform.

## Acceptance Criteria

1. The registration form asks for: **first name, last name, email, mobile number, password, gender**.
2. **Given** the email or mobile number is already registered, **when** I submit, **then** I see a clear message and a link to log in or recover my account.
3. The password must meet the configured password policy (see US-63).
4. **When** I submit valid data, **then** my account is created as *not yet activated* and an activation code is sent to my mobile (US-06).
5. The gender field uses respectful, culturally appropriate wording (NFR-158).

## Definition of Done

This story also has to meet the [Global Definition of Done](README.md#global-definition-of-done): Arabic (RTL) + English, WCAG 2.1 AA, responsive, performance targets, RBAC, encryption, error handling, Hijri dates, culturally appropriate wording, automated tests.
