# US-14: Set my job preferences

| Field | Value |
|---|---|
| **Epic** | E3: Job Seeker Profile Management |
| **Role** | Job Seeker |
| **Priority** | Must |
| **Phase** | 1 |
| **Bounded Context** | Job Seeker Profile |
| **SRS Reference** | FR-06 (Preferences), FR-09, FR-89 |
| **Status** | Draft |

## User Story

**As a** Job Seeker, **I want** to set my preferred job type, industry, location, salary and work arrangement **so that** I get recommendations I actually want.

## Acceptance Criteria

1. I can set: job type, industry, preferred location(s), desired salary range, and work arrangement (physical, online, hybrid).
2. **When** I change my preferences, **then** my job recommendations are re-ranked to respect them (FR-89).
3. Preferences are optional. Leaving them empty does not block recommendations.

## Definition of Done

This story also has to meet the [Global Definition of Done](README.md#global-definition-of-done): Arabic (RTL) + English, WCAG 2.1 AA, responsive, performance targets, RBAC, encryption, error handling, Hijri dates, culturally appropriate wording, automated tests.
