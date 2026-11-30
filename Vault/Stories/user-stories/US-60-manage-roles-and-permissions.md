# US-60: Manage roles and permissions

| Field | Value |
|---|---|
| **Epic** | E10: Administration & Moderation |
| **Role** | Administrator |
| **Priority** | Must |
| **Phase** | 1 |
| **Bounded Context** | Identity & Access |
| **SRS Reference** | FR-51, §4.1 (Administrators: users/roles/permissions management), NFR-24, NFR-144 |
| **Status** | Draft |

## User Story

**As an** Administrator, **I want** to manage user roles and permissions **so that** each person sees only what they are allowed to.

## Acceptance Criteria

1. I can create and edit roles (e.g. Verification Officer, Content Editor, Matching Policy Owner) and assign permissions.
2. I can assign roles to admin users.
3. Permission changes take effect at the user's next request.
4. Every change is audited.

## Definition of Done

This story also has to meet the [Global Definition of Done](README.md#global-definition-of-done): Arabic (RTL) + English, WCAG 2.1 AA, responsive, performance targets, RBAC, encryption, error handling, Hijri dates, culturally appropriate wording, automated tests.
