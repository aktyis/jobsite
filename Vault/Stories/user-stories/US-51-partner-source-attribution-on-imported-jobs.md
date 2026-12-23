# US-51: Partner source attribution on imported jobs

| Field | Value |
|---|---|
| **Epic** | E9: Partner Job Site Integration |
| **Role** | Job Seeker |
| **Priority** | Must |
| **Phase** | 1 |
| **Bounded Context** | Partner Integration, Job Posting |
| **SRS Reference** | FR-30 |
| **Status** | Draft |

## User Story

**As a** Job Seeker, **I want** to see which site a job came from, with a link to the original advert **so that** I know the source and can apply there if needed.

## Acceptance Criteria

1. Every imported job is automatically tagged with its source, e.g. "Source: samplejobsite.ps".
2. The job shows a **backlink** to the original advertisement.
3. Imported jobs follow the same lifecycle, search and matching rules as directly posted jobs.

## Definition of Done

This story also has to meet the [Global Definition of Done](README.md#global-definition-of-done): Arabic (RTL) + English, WCAG 2.1 AA, responsive, performance targets, RBAC, encryption, error handling, Hijri dates, culturally appropriate wording, automated tests.
