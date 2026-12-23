# US-22: Ranked results with AI-recommended jobs

| Field | Value |
|---|---|
| **Epic** | E4: Job Search & Discovery |
| **Role** | Job Seeker |
| **Priority** | Must |
| **Phase** | 1 |
| **Bounded Context** | Job Discovery, Matching & Recommendation |
| **SRS Reference** | FR-63 |
| **Status** | Draft |

## User Story

**As a** Job Seeker, **I want** search results ranked by relevance and my skills match, with AI-recommended jobs when I'm logged in **so that** the best jobs appear first.

## Acceptance Criteria

1. Results can be sorted by relevance/match, date posted and deadline.
2. **Given** I am logged in, **then** results show my **match percentage**, and a "Recommended for you" section shows AI-matched jobs.
3. **Given** I am a guest, **then** results are ranked by relevance only, with no match percentage.

## Definition of Done

This story also has to meet the [Global Definition of Done](README.md#global-definition-of-done): Arabic (RTL) + English, WCAG 2.1 AA, responsive, performance targets, RBAC, encryption, error handling, Hijri dates, culturally appropriate wording, automated tests.
