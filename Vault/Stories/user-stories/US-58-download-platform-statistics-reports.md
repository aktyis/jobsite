# US-58: Download platform statistics reports

| Field | Value |
|---|---|
| **Epic** | E10: Administration & Moderation |
| **Role** | Administrator |
| **Priority** | Must |
| **Phase** | 1 |
| **Bounded Context** | Back-Office & Moderation |
| **SRS Reference** | FR-46 |
| **Status** | Draft |

## User Story

**As an** Administrator, **I want** to download reports on postings, registrations, searches and interactions **so that** MoL/PEF can monitor the platform.

## Acceptance Criteria

1. Available reports:
   - job postings by **sector, region and industry**
   - user registrations
   - **top searches** by job seekers and employers
   - user interactions with job offers
   - overall system metrics
2. Each report can be filtered by date range and downloaded (at least CSV/Excel).
3. Only authorized admin roles can access reports.
4. *Note:* the full custom report builder and BI integration (FR-135–142) are Phase 2.

## Definition of Done

This story also has to meet the [Global Definition of Done](README.md#global-definition-of-done): Arabic (RTL) + English, WCAG 2.1 AA, responsive, performance targets, RBAC, encryption, error handling, Hijri dates, culturally appropriate wording, automated tests.
