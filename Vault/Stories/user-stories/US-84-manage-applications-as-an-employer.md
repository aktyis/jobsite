# US-84: Manage applications as an employer

| Field | Value |
|---|---|
| **Epic** | E15: Job Applications |
| **Role** | Employer |
| **Priority** | Must |
| **Phase** | 1 |
| **Bounded Context** | Application Tracking |
| **SRS Reference** | §4.1 (Employer: "Recruitment workflow management interface") |
| **Status** | Draft |

> **Scope:** confirmed for Phase 1 on 2026-11-28 (Q-SCOPE-01). The SRS implies applications (§4.1, NFR-08) but has no FR, so these stories define the behavior.

## User Story

**As an** Employer, **I want** to review applications and move them through stages **so that** I can manage recruitment.

## Acceptance Criteria

1. I see all applications for each of my jobs.
2. I can move an application through stages (e.g. Viewed → Shortlisted → Hired / Rejected).
3. Marking a candidate as **Hired** records the outcome (needed for matching feedback, and for Phase 2 statistics FR-126).

## Definition of Done

This story also has to meet the [Global Definition of Done](README.md#global-definition-of-done): Arabic (RTL) + English, WCAG 2.1 AA, responsive, performance targets, RBAC, encryption, error handling, Hijri dates, culturally appropriate wording, automated tests.
