# US-61: Live login dashboard *(needs confirmation)*

| Field | Value |
|---|---|
| **Epic** | E10: Administration & Moderation |
| **Role** | Administrator |
| **Priority** | Deferred (out of Phase 1) |
| **Phase** | 1 |
| **Bounded Context** | Back-Office & Moderation, Activity Tracking |
| **SRS Reference** | FR-119 |
| **Status** | Draft |

## User Story

**As an** Administrator, **I want** a live dashboard showing current logins, the number of current logins and the last sessions, with links to those users' profiles **so that** I can monitor platform use.

## Acceptance Criteria

1. The dashboard shows the number of users currently logged in and a list of current sessions.
2. It shows the last sessions, each with a link to the user's profile.
3. Data refreshes automatically (near real-time).

## Notes

- ⚠️ FR-119 uses lowercase "should" and no SHALL/SHOULD keyword, so its phase is unclear. Confirm with MoL.

## Definition of Done

This story also has to meet the [Global Definition of Done](README.md#global-definition-of-done): Arabic (RTL) + English, WCAG 2.1 AA, responsive, performance targets, RBAC, encryption, error handling, Hijri dates, culturally appropriate wording, automated tests.
