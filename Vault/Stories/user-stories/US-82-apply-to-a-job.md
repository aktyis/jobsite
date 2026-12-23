# US-82: Apply to a job

| Field | Value |
|---|---|
| **Epic** | E15: Job Applications |
| **Role** | Job Seeker |
| **Priority** | Must |
| **Phase** | 1 |
| **Bounded Context** | Application Tracking |
| **SRS Reference** | §4.1, NFR-08 |
| **Status** | Draft |

> **Scope:** confirmed for Phase 1 on 2026-11-28 (Q-SCOPE-01). The SRS implies applications (§4.1, NFR-08) but has no FR, so these stories define the behavior.

## User Story

**As a** Job Seeker, **I want** to apply to a job on the platform **so that** the employer receives my profile.

## Acceptance Criteria

1. **When** I click *Apply* on an active job, **then** my current profile (and CV, if uploaded) is submitted to the employer.
2. I cannot apply twice to the same job.
3. I receive a confirmation, and the employer is notified.
4. **Given** a partner-imported job, **then** I am redirected to the original advert instead (FR-30), unless MoL/PEF decide otherwise.
5. The system handles at least 100 applications per minute at peak (NFR-08).

## Definition of Done

This story also has to meet the [Global Definition of Done](README.md#global-definition-of-done): Arabic (RTL) + English, WCAG 2.1 AA, responsive, performance targets, RBAC, encryption, error handling, Hijri dates, culturally appropriate wording, automated tests.
