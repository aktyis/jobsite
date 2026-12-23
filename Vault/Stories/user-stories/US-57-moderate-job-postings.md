# US-57: Moderate job postings

| Field | Value |
|---|---|
| **Epic** | E10: Administration & Moderation |
| **Role** | Administrator |
| **Priority** | Must |
| **Phase** | 1 |
| **Bounded Context** | Back-Office & Moderation, Job Posting |
| **SRS Reference** | FR-45, NFR-147, NFR-161 |
| **Status** | Draft |

## User Story

**As an** Administrator, **I want** to oversee job postings and suspend or remove inappropriate ones **so that** job seekers are protected.

## Acceptance Criteria

1. I can view active and inactive postings and their change history.
2. I can **suspend** or **remove** a posting that violates platform policy, with a mandatory reason.
3. **When** I suspend a job, **then** its status becomes **Suspended**, it disappears from search and recommendations right away, and the employer is notified with the reason. The employer cannot resume it; only moderation can reinstate it.
4. Every moderation action is audited.

## Definition of Done

This story also has to meet the [Global Definition of Done](README.md#global-definition-of-done): Arabic (RTL) + English, WCAG 2.1 AA, responsive, performance targets, RBAC, encryption, error handling, Hijri dates, culturally appropriate wording, automated tests.
