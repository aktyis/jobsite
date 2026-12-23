# US-59: Configure the matching threshold and weights

| Field | Value |
|---|---|
| **Epic** | E10: Administration & Moderation |
| **Role** | Matching Policy Owner |
| **Priority** | Must |
| **Phase** | 1 |
| **Bounded Context** | Matching & Recommendation (command from Back-Office) |
| **SRS Reference** | FR-75, FR-78 |
| **Status** | Draft |

## User Story

**As a** Matching Policy Owner, **I want** to set the minimum match threshold and the importance of each matching factor **so that** MoL controls what counts as a good match.

## Acceptance Criteria

1. I can set the platform-wide minimum match threshold (e.g. 60%).
2. I can adjust the weight of each factor: skills, education, training, location, experience and salary.
3. **When** I save, **then** the new settings apply to new rankings, and existing matches are recalculated in the background.
4. Every change is versioned and audited, and I can roll back to a previous version.

## Definition of Done

This story also has to meet the [Global Definition of Done](README.md#global-definition-of-done): Arabic (RTL) + English, WCAG 2.1 AA, responsive, performance targets, RBAC, encryption, error handling, Hijri dates, culturally appropriate wording, automated tests.
