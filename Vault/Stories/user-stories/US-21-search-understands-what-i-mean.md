# US-21: Search understands what I mean

| Field | Value |
|---|---|
| **Epic** | E4: Job Search & Discovery |
| **Role** | Job Seeker |
| **Priority** | Must |
| **Phase** | 1 |
| **Bounded Context** | Job Discovery, CV & Job Posting Analysis |
| **SRS Reference** | FR-61, FR-73 |
| **Status** | Draft |

## User Story

**As a** Job Seeker, **I want** the search to understand the meaning of my query, not just exact words **so that** I find relevant jobs even with different wording.

## Acceptance Criteria

1. **Given** I search for a synonym or related term (e.g. "bookkeeper"), **then** jobs titled with an equivalent term (e.g. "accountant") are included.
2. **Given** I search in Arabic, **then** relevant jobs posted in English are also found, and the reverse.
3. Exact keyword matches still rank above purely semantic matches when relevance is equal.

## Definition of Done

This story also has to meet the [Global Definition of Done](README.md#global-definition-of-done): Arabic (RTL) + English, WCAG 2.1 AA, responsive, performance targets, RBAC, encryption, error handling, Hijri dates, culturally appropriate wording, automated tests.
