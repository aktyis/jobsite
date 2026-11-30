# US-81: Apply data retention to activity logs

| Field | Value |
|---|---|
| **Epic** | E14: Activity Tracking & Data Retention |
| **Role** | Administrator |
| **Priority** | Must |
| **Phase** | 1 |
| **Bounded Context** | Activity Tracking |
| **SRS Reference** | FR-118, NFR-41 |
| **Status** | Draft |

## User Story

**As an** Administrator, **I want** activity logs kept only as long as regulations allow **so that** the platform complies with data protection law.

## Acceptance Criteria

1. A configurable retention period is defined for each activity type.
2. Logs older than their retention period are deleted or anonymized automatically.
3. Each purge run is recorded (date, number of records) for compliance evidence.

## Definition of Done

This story also has to meet the [Global Definition of Done](README.md#global-definition-of-done): Arabic (RTL) + English, WCAG 2.1 AA, responsive, performance targets, RBAC, encryption, error handling, Hijri dates, culturally appropriate wording, automated tests.
