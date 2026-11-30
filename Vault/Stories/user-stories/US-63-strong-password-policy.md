# US-63: Strong password policy

| Field | Value |
|---|---|
| **Epic** | E11: Authentication & Account Security |
| **Role** | Administrator |
| **Priority** | Must |
| **Phase** | 1 |
| **Bounded Context** | Identity & Access |
| **SRS Reference** | FR-50, NFR-23 |
| **Status** | Draft |

## User Story

**As an** Administrator, **I want** a strong, configurable password policy **so that** accounts are hard to break into.

## Acceptance Criteria

1. Passwords must meet configurable rules (minimum length, character types).
2. The password field shows the rules and a strength indicator while typing.
3. Rule changes apply to new passwords and password changes.

## Definition of Done

This story also has to meet the [Global Definition of Done](README.md#global-definition-of-done): Arabic (RTL) + English, WCAG 2.1 AA, responsive, performance targets, RBAC, encryption, error handling, Hijri dates, culturally appropriate wording, automated tests.
