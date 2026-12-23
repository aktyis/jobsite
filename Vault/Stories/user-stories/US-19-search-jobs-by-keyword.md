# US-19: Search jobs by keyword

| Field | Value |
|---|---|
| **Epic** | E4: Job Search & Discovery |
| **Role** | Job Seeker |
| **Priority** | Must |
| **Phase** | 1 |
| **Bounded Context** | Job Discovery |
| **SRS Reference** | FR-59, FR-60 (basic) |
| **Status** | Draft |

## User Story

**As a** Job Seeker, **I want** to search jobs with a single keyword **so that** I can quickly find relevant openings.

## Acceptance Criteria

1. **When** I enter a keyword, **then** I see matching active jobs within 2 seconds (NFR-02).
2. Search works with Arabic and English keywords.
3. **Given** no results, **then** I see suggestions (e.g. similar terms, removing filters).

## Definition of Done

This story also has to meet the [Global Definition of Done](README.md#global-definition-of-done): Arabic (RTL) + English, WCAG 2.1 AA, responsive, performance targets, RBAC, encryption, error handling, Hijri dates, culturally appropriate wording, automated tests.
