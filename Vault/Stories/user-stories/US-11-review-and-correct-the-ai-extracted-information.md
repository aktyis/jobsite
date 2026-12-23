# US-11: Review and correct the AI-extracted information

| Field | Value |
|---|---|
| **Epic** | E2: Job Seeker Registration & Onboarding |
| **Role** | Job Seeker |
| **Priority** | Must |
| **Phase** | 1 |
| **Bounded Context** | Job Seeker Profile, CV & Job Posting Analysis |
| **SRS Reference** | FR-83, FR-84 |
| **Status** | Draft |

## User Story

**As a** Job Seeker, **I want** to see which extracted fields the AI is unsure about and correct them **so that** my profile is accurate.

## Acceptance Criteria

1. Each extracted field shows a **confidence indicator**. Low-confidence fields are highlighted as "please check".
2. I can edit, accept or delete any extracted field before it is saved to my profile.
3. **When** I correct a field, **then** my correction is saved and sent back as parser feedback (`ParsedInformationCorrected`).
4. My matching profile is rebuilt after I confirm my changes.

## Definition of Done

This story also has to meet the [Global Definition of Done](README.md#global-definition-of-done): Arabic (RTL) + English, WCAG 2.1 AA, responsive, performance targets, RBAC, encryption, error handling, Hijri dates, culturally appropriate wording, automated tests.
