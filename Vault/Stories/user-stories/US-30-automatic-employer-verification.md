# US-30: Automatic employer verification

| Field | Value |
|---|---|
| **Epic** | E6: Employer Registration & Verification |
| **Role** | Employer |
| **Priority** | Must |
| **Phase** | 1 |
| **Bounded Context** | Employer (through an ACL to the government registry) |
| **SRS Reference** | FR-15 |
| **Status** | Draft |

## User Story

**As an** Employer, **I want** my company to be verified automatically from official records **so that** I get trusted status quickly.

## Acceptance Criteria

1. The system checks the **registration number, VAT number and registered mobile number** against government records.
2. **When** all checks pass, **then** my account is marked **Verified** and I am notified.
3. **When** a check fails or the registry is unavailable, **then** my account goes to manual verification (US-31) and I am told what happens next.
4. ⚠️ *Dependency:* government database integration (FR-104) is SHOULD (Phase 2). Phase 1 needs a minimal registry lookup, or manual verification becomes the default path.

## Definition of Done

This story also has to meet the [Global Definition of Done](README.md#global-definition-of-done): Arabic (RTL) + English, WCAG 2.1 AA, responsive, performance targets, RBAC, encryption, error handling, Hijri dates, culturally appropriate wording, automated tests.
