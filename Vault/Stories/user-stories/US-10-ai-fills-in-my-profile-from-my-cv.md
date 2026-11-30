# US-10: AI fills in my profile from my CV

| Field | Value |
|---|---|
| **Epic** | E2: Job Seeker Registration & Onboarding |
| **Role** | Job Seeker |
| **Priority** | Must |
| **Phase** | 1 |
| **Bounded Context** | CV & Job Posting Analysis |
| **SRS Reference** | FR-05, FR-79–82 |
| **Status** | Draft |

## User Story

**As a** Job Seeker, **I want** the system to read my CV and fill in my profile automatically **so that** onboarding is faster.

## Acceptance Criteria

1. **When** my CV is uploaded, **then** the system extracts: personal details, contact information, education history, work experience, skills, certifications and achievements (FR-80).
2. Parsing works for **Arabic and English** CVs (FR-81).
3. Extracted skills are mapped to standardized skills in the taxonomy (FR-82).
4. Extracted data is placed in my profile as **suggestions to confirm**. Existing confirmed data is not overwritten silently.
5. **Given** parsing fails, **then** I am told so and can continue with the manual form (US-07).

## Definition of Done

This story also has to meet the [Global Definition of Done](README.md#global-definition-of-done): Arabic (RTL) + English, WCAG 2.1 AA, responsive, performance targets, RBAC, encryption, error handling, Hijri dates, culturally appropriate wording, automated tests.
