# US-25: Personalized, ranked job recommendations

| Field | Value |
|---|---|
| **Epic** | E5: Job Recommendations (Job Seeker side) |
| **Role** | Job Seeker |
| **Priority** | Must |
| **Phase** | 1 |
| **Bounded Context** | Matching & Recommendation |
| **SRS Reference** | FR-70–71, FR-73, FR-75–77, FR-85, FR-87–89 |
| **Status** | Draft |

## User Story

**As a** Job Seeker, **I want** to see jobs ranked by how well they match me **so that** I can focus on the most suitable opportunities.

## Acceptance Criteria

1. Each recommended job shows a **match percentage** calculated from at least: skill overlap, education match, training match, location match, experience range, and salary expectation range (FR-71).
2. Jobs are ordered from highest to lowest match (FR-76).
3. Only jobs at or above the **minimum match threshold** set by the administrator (e.g. 60%) are shown (FR-75).
4. Recommendations consider my profile, preferences (location, salary, work arrangement) and platform activity (FR-85, FR-89).
5. Recommendations combine content-based filtering (jobs similar to ones I liked) and collaborative filtering (what similar users engaged with) (FR-87, FR-88).
6. Matching understands meaning beyond keywords (FR-73), and recommendations refresh within 5 seconds of a profile change (NFR-03).

## Definition of Done

This story also has to meet the [Global Definition of Done](README.md#global-definition-of-done): Arabic (RTL) + English, WCAG 2.1 AA, responsive, performance targets, RBAC, encryption, error handling, Hijri dates, culturally appropriate wording, automated tests.
