# US-52: Manage user accounts

| Field | Value |
|---|---|
| **Epic** | E10: Administration & Moderation |
| **Role** | Administrator |
| **Priority** | Must |
| **Phase** | 1 |
| **Bounded Context** | Back-Office & Moderation |
| **SRS Reference** | FR-37, FR-38, FR-39 |
| **Status** | Draft |

## User Story

**As an** Administrator, **I want** to view, approve, ban, deactivate and monitor user accounts **so that** the platform stays safe and well managed.

## Acceptance Criteria

1. I can search and view job seekers and employers, with their account status.
2. I can approve, ban or deactivate an account (with a reason) and reset credentials.
3. I can add and manage core entities: job seekers, employers and job offerings (FR-38).
4. **When** I ban or deactivate an account, **then** the user cannot log in, and their profile or jobs are hidden.

## Definition of Done

This story also has to meet the [Global Definition of Done](README.md#global-definition-of-done): Arabic (RTL) + English, WCAG 2.1 AA, responsive, performance targets, RBAC, encryption, error handling, Hijri dates, culturally appropriate wording, automated tests.
