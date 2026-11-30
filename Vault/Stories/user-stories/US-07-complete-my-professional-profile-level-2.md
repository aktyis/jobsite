# US-07: Complete my professional profile (Level 2)

| Field | Value |
|---|---|
| **Epic** | E2: Job Seeker Registration & Onboarding |
| **Role** | Job Seeker |
| **Priority** | Must |
| **Phase** | 1 |
| **Bounded Context** | Job Seeker Profile |
| **SRS Reference** | FR-03 (Level 2), FR-06 |
| **Status** | Draft |

## User Story

**As a** Job Seeker, **I want** to add my education, experience, skills and other details through a step-by-step form **so that** I can be matched to suitable jobs.

## Acceptance Criteria

1. The stepwise form has these sections, with popup guidance prompts:
   - **Education:** degree, institution
   - **Experience:** company, role, duration
   - **Skills:** primary or secondary, soft or hard
   - **Training & certificates**
   - **Recent salary** (clearly marked optional)
   - **Current address** and **permanent address/residence**
2. Skills are chosen from the standardized Skills Taxonomy, with type-ahead suggestions in Arabic and English (FR-56, FR-82).
3. I can save progress and continue later without losing entered data.
4. **When** I complete Level 2, **then** my profile becomes eligible for matching. The `OnboardingLevelCompleted` and `ProfileUpdated` events are published.

## Definition of Done

This story also has to meet the [Global Definition of Done](README.md#global-definition-of-done): Arabic (RTL) + English, WCAG 2.1 AA, responsive, performance targets, RBAC, encryption, error handling, Hijri dates, culturally appropriate wording, automated tests.
