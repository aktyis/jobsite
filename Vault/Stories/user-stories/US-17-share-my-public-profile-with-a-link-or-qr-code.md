# US-17: Share my public profile with a link or QR code

| Field | Value |
|---|---|
| **Epic** | E3: Job Seeker Profile Management |
| **Role** | Job Seeker |
| **Priority** | Must |
| **Phase** | 1 |
| **Bounded Context** | Job Seeker Profile |
| **SRS Reference** | FR-11 |
| **Status** | Draft |

## User Story

**As a** Job Seeker, **I want** a shareable public profile link and QR code **so that** I can share my profile with employers outside the platform.

## Acceptance Criteria

1. The link and QR code are generated **only if I turn this feature on**.
2. The public page shows only the fields I have marked as public. It never shows my mobile number or email unless I choose to.
3. **When** I turn the feature off or make my profile private, **then** the link and QR code stop working.

## Definition of Done

This story also has to meet the [Global Definition of Done](README.md#global-definition-of-done): Arabic (RTL) + English, WCAG 2.1 AA, responsive, performance targets, RBAC, encryption, error handling, Hijri dates, culturally appropriate wording, automated tests.
