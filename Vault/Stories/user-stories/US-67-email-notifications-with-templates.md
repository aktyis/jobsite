# US-67: Email notifications with templates

| Field | Value |
|---|---|
| **Epic** | E12: Notifications |
| **Role** | registered user |
| **Priority** | Must |
| **Phase** | 1 |
| **Bounded Context** | Notification |
| **SRS Reference** | FR-143, FR-144, FR-148 |
| **Status** | Draft |

## User Story

**As a** registered user, **I want** email notifications for important events **so that** I don't miss anything, **and as an** Administrator **I want** to manage the email templates.

## Acceptance Criteria

1. Emails are sent for important events (e.g. activation, verification result, new matches, shortlist ready, job expiry, saved-search alerts).
2. Administrators can edit templates with dynamic content (e.g. name, job title, link), in Arabic and English.
3. Every marketing or digest email has an unsubscribe link (anti-spam compliance, FR-148).

## Definition of Done

This story also has to meet the [Global Definition of Done](README.md#global-definition-of-done): Arabic (RTL) + English, WCAG 2.1 AA, responsive, performance targets, RBAC, encryption, error handling, Hijri dates, culturally appropriate wording, automated tests.
