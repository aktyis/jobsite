# US-56: Manage taxonomies and reference data

| Field | Value |
|---|---|
| **Epic** | E10: Administration & Moderation |
| **Role** | Administrator |
| **Priority** | Must |
| **Phase** | 1 |
| **Bounded Context** | Skills & Occupation Taxonomy |
| **SRS Reference** | FR-43, FR-44 |
| **Status** | Draft |

## User Story

**As an** Administrator, **I want** to manage the skills list, occupations catalog, training programs and other reference values **so that** matching uses accurate, standard terms.

## Acceptance Criteria

1. I can view, add, edit and retire skills, occupations, training programs and other reference values, with Arabic and English labels.
2. Retired items are not offered for new selection, but existing profiles and jobs that use them are flagged, not broken.
3. Every change creates a new taxonomy version and is audited, and matching data is updated (`TaxonomyUpdated`).
4. I can import or export reference files (e.g. CSV) (FR-43).

## Definition of Done

This story also has to meet the [Global Definition of Done](README.md#global-definition-of-done): Arabic (RTL) + English, WCAG 2.1 AA, responsive, performance targets, RBAC, encryption, error handling, Hijri dates, culturally appropriate wording, automated tests.
