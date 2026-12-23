# US-02: Prompt to register when a guest takes action

| Field | Value |
|---|---|
| **Epic** | E1: Guest Access & Public Pages |
| **Role** | Guest User |
| **Priority** | Must |
| **Phase** | 1 |
| **Bounded Context** | Job Discovery / Identity & Access |
| **SRS Reference** | §4.1 Guest User |
| **Status** | Draft |

## User Story

**As a** Guest User, **I want** to be asked to register or log in when I try to apply, save a job or subscribe to alerts **so that** I understand why an account is needed.

## Acceptance Criteria

1. **Given** I am a guest, **when** I click *Apply*, *Save (heart)* or *Subscribe to notifications*, **then** a register/login prompt appears.
2. **When** I complete registration or login from that prompt, **then** I return to the same job, and the action I started is completed or offered again.
3. **When** I close the prompt, **then** I stay on the page and can keep browsing.

## Definition of Done

This story also has to meet the [Global Definition of Done](README.md#global-definition-of-done): Arabic (RTL) + English, WCAG 2.1 AA, responsive, performance targets, RBAC, encryption, error handling, Hijri dates, culturally appropriate wording, automated tests.
