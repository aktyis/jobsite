# US-50: Configure data mapping to the standard schema

| Field | Value |
|---|---|
| **Epic** | E9: Partner Job Site Integration |
| **Role** | Partner Job Site |
| **Priority** | Must |
| **Phase** | 1 |
| **Bounded Context** | Partner Integration |
| **SRS Reference** | FR-25, FR-56 |
| **Status** | Draft |

## User Story

**As a** Partner Job Site, **I want** to map my job fields to the platform's standard schema **so that** my jobs are imported correctly.

## Acceptance Criteria

1. I can see the platform's standard job schema (based on Schema.org JobPosting) with field descriptions and validation rules.
2. I can map each of my fields to a standard field and save the mapping.
3. Required standard fields that are not mapped are flagged before the mapping can be activated.
4. ⚠️ *Open question:* the push API (FR-24) and pull model (FR-100) are SHOULD. The Phase 1 delivery channel for partner jobs must be confirmed (e.g. file import).

## Definition of Done

This story also has to meet the [Global Definition of Done](README.md#global-definition-of-done): Arabic (RTL) + English, WCAG 2.1 AA, responsive, performance targets, RBAC, encryption, error handling, Hijri dates, culturally appropriate wording, automated tests.
