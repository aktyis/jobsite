# US-36: Create a job posting with a structured form

| Field | Value |
|---|---|
| **Epic** | E7: Job Posting Management |
| **Role** | Employer |
| **Priority** | Must |
| **Phase** | 1 |
| **Bounded Context** | Job Posting |
| **SRS Reference** | FR-54, FR-55 |
| **Status** | Draft |

## User Story

**As an** Employer, **I want** to create a job posting with a structured form **so that** my job is clear and can be matched accurately.

## Acceptance Criteria

1. The form includes: job title, summary, required skills (typed, pasted or from an uploaded file), contract type (full-time, part-time, training, project-based), required education level, application deadline with optional **auto-close**, work format (physical with location, online, hybrid), gender, number of employees, required languages with proficiency, and an optional external job link.
2. Required fields are validated before saving. I can save as **Draft**.
3. **When** I publish, **then** the status becomes **Active** and the job appears in search (`JobPublished`).

## Definition of Done

This story also has to meet the [Global Definition of Done](README.md#global-definition-of-done): Arabic (RTL) + English, WCAG 2.1 AA, responsive, performance targets, RBAC, encryption, error handling, Hijri dates, culturally appropriate wording, automated tests.
