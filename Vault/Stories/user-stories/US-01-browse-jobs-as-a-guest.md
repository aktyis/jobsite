# US-01: Browse jobs as a guest

| Field | Value |
|---|---|
| **Epic** | E1: Guest Access & Public Pages |
| **Role** | Guest User |
| **Priority** | Must |
| **Phase** | 1 |
| **Bounded Context** | Job Discovery |
| **SRS Reference** | §4.1 Guest User |
| **Status** | Draft |

## User Story

**As a** Guest User, **I want** to browse available job listings with basic filters **so that** I can see what opportunities exist before I register.

## Acceptance Criteria

1. **Given** I am not logged in, **when** I open the job listing page, **then** I see active job postings without being asked to log in.
2. **Given** I am on the listing page, **when** I filter by **location**, **sector** or **date posted**, **then** only matching active jobs are shown.
3. **Given** a job is paused, expired, archived or suspended, **then** it never appears to guests.
4. **Given** I open a job, **then** I can see the job details. For partner jobs, I also see the source and a backlink (FR-30).
5. Public job pages are SEO-optimized: unique title and description, and Schema.org JobPosting markup (§4.1, FR-56).

## Definition of Done

This story also has to meet the [Global Definition of Done](README.md#global-definition-of-done): Arabic (RTL) + English, WCAG 2.1 AA, responsive, performance targets, RBAC, encryption, error handling, Hijri dates, culturally appropriate wording, automated tests.
