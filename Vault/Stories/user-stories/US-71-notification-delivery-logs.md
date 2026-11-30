# US-71: Notification delivery logs

| Field | Value |
|---|---|
| **Epic** | E12: Notifications |
| **Role** | Administrator |
| **Priority** | Must |
| **Phase** | 1 |
| **Bounded Context** | Notification |
| **SRS Reference** | FR-147, FR-159 |
| **Status** | Draft |

## User Story

**As an** Administrator, **I want** all email and SMS notifications logged with their delivery status **so that** I can troubleshoot delivery problems.

## Acceptance Criteria

1. Every email and SMS is logged with: recipient (masked), type, time and delivery status (sent, delivered, failed).
2. I can search the logs by user, type, status and date.
3. Failed deliveries are retried according to configuration, and the final failure is visible.

## Definition of Done

This story also has to meet the [Global Definition of Done](README.md#global-definition-of-done): Arabic (RTL) + English, WCAG 2.1 AA, responsive, performance targets, RBAC, encryption, error handling, Hijri dates, culturally appropriate wording, automated tests.
