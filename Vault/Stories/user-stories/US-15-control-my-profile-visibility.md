# US-15: Control my profile visibility

| Field | Value |
|---|---|
| **Epic** | E3: Job Seeker Profile Management |
| **Role** | Job Seeker |
| **Priority** | Must |
| **Phase** | 1 |
| **Bounded Context** | Job Seeker Profile |
| **SRS Reference** | FR-10, FR-94 |
| **Status** | Draft |

## User Story

**As a** Job Seeker, **I want** to set my profile as public or private **so that** I control who can see my information.

## Acceptance Criteria

1. I can switch between **public** and **private** at any time.
2. **Given** my profile is private, **then** I do not appear in employer candidate searches or candidate recommendations (FR-94), and my public profile link does not work.
3. **Given** my profile is private, **then** I can still search for jobs and receive job recommendations.

## Definition of Done

This story also has to meet the [Global Definition of Done](README.md#global-definition-of-done): Arabic (RTL) + English, WCAG 2.1 AA, responsive, performance targets, RBAC, encryption, error handling, Hijri dates, culturally appropriate wording, automated tests.
