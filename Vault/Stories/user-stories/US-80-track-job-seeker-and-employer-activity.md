# US-80: Track job seeker and employer activity

| Field | Value |
|---|---|
| **Epic** | E14: Activity Tracking & Data Retention |
| **Role** | Administrator |
| **Priority** | Must |
| **Phase** | 1 |
| **Bounded Context** | Activity Tracking |
| **SRS Reference** | FR-115, FR-116, FR-117 |
| **Status** | Draft |

## User Story

**As an** Administrator, **I want** user activities to be recorded **so that** we can analyze platform use and improve recommendations.

## Acceptance Criteria

1. Job seeker activities are recorded: profile views, job searches, job views, saved jobs, applications and other interactions (FR-116).
2. Employer activities are recorded: job postings and candidate searches (FR-117).
3. Records hold IDs and activity type, not unnecessary personal data (NFR-39).
4. Relevant activities feed the recommendations as behavior signals (FR-87).

## Definition of Done

This story also has to meet the [Global Definition of Done](README.md#global-definition-of-done): Arabic (RTL) + English, WCAG 2.1 AA, responsive, performance targets, RBAC, encryption, error handling, Hijri dates, culturally appropriate wording, automated tests.
