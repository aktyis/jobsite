# US-09: Upload my CV

| Field | Value |
|---|---|
| **Epic** | E2: Job Seeker Registration & Onboarding |
| **Role** | Job Seeker |
| **Priority** | Must |
| **Phase** | 1 |
| **Bounded Context** | Job Seeker Profile, Document & Language Services |
| **SRS Reference** | FR-04 |
| **Status** | Draft |

## User Story

**As a** Job Seeker, **I want** to upload my CV **so that** I don't have to type everything manually.

## Acceptance Criteria

1. I can upload a CV in **PDF, DOCX or TXT** format.
2. **Given** I upload an unsupported format or a file over the size limit, **then** I see a clear error explaining the allowed formats and size.
3. **When** the upload succeeds, **then** the CV is stored securely, linked to my profile, and sent for AI parsing (US-10).
4. I can replace my CV with a newer version at any time.

## Definition of Done

This story also has to meet the [Global Definition of Done](README.md#global-definition-of-done): Arabic (RTL) + English, WCAG 2.1 AA, responsive, performance targets, RBAC, encryption, error handling, Hijri dates, culturally appropriate wording, automated tests.
