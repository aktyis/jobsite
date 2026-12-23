# US-03: Clear privacy policy and cookie consent

| Field | Value |
|---|---|
| **Epic** | E1: Guest Access & Public Pages |
| **Role** | Guest User |
| **Priority** | Must |
| **Phase** | 1 |
| **Bounded Context** | Content (front-end) |
| **SRS Reference** | §4.1 Guest User, NFR-40 |
| **Status** | Draft |

## User Story

**As a** Guest User, **I want** a clear privacy policy and cookie consent banner **so that** I know how my data is collected and used.

## Acceptance Criteria

1. **Given** it is my first visit, **then** a cookie consent banner appears, written in plain Arabic or English.
2. **When** I decline non-essential cookies, **then** no analytics or tracking cookies are set.
3. A link to the privacy policy is visible on every page, and the policy states what data is collected, why, and for how long.
4. My consent choice is remembered and can be changed later.

## Definition of Done

This story also has to meet the [Global Definition of Done](README.md#global-definition-of-done): Arabic (RTL) + English, WCAG 2.1 AA, responsive, performance targets, RBAC, encryption, error handling, Hijri dates, culturally appropriate wording, automated tests.
