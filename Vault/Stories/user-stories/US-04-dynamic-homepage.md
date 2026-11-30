# US-04: Dynamic homepage

| Field | Value |
|---|---|
| **Epic** | E1: Guest Access & Public Pages |
| **Role** | Guest User or registered user |
| **Priority** | Must |
| **Phase** | 1 |
| **Bounded Context** | Job Discovery, Content |
| **SRS Reference** | §4.1 (all user interfaces) |
| **Status** | Draft |

## User Story

**As a** Guest User or registered user, **I want** a homepage showing the latest jobs, featured opportunities and sector news or career advice **so that** I can quickly find what's relevant.

## Acceptance Criteria

1. The homepage shows: the latest active job postings, featured opportunities, and the latest news or career advice articles.
2. Content updates automatically when new jobs or articles are published, without a manual page edit.
3. The homepage loads in < 3 s (DoD-4) and stays usable on a slow mobile connection.

## Definition of Done

This story also has to meet the [Global Definition of Done](README.md#global-definition-of-done): Arabic (RTL) + English, WCAG 2.1 AA, responsive, performance targets, RBAC, encryption, error handling, Hijri dates, culturally appropriate wording, automated tests.
