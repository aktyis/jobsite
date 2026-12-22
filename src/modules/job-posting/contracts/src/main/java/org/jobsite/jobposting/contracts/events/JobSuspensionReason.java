package org.jobsite.jobposting.contracts.events;

/**
 * Closed reason code for a moderation suspension, carried by {@link JobSuspended} (Event Map #28).
 *
 * <p>Replaces the moderator's free-text reason in the payload (§Q P3-BC07-P01; G-W2 P3-OUTBOX-PII
 * (c): no free-text PII in event payloads). The moderator's optional free note stays inside BC-07
 * and never enters an event payload. BC-15 renders one employer-facing text per code.
 *
 * <p>New codes may be added (consumers must treat an unknown code as {@link #POLICY_VIOLATION});
 * existing codes are never renamed or removed.
 */
public enum JobSuspensionReason {
  /** Content deemed inappropriate or offensive (FR-45 "deemed inappropriate"; NFR-147). */
  INAPPROPRIATE_CONTENT,
  /** Misleading, fake or fraudulent offer (US-57 "so that job seekers are protected"). */
  MISLEADING_OR_FRAUDULENT,
  /** Discriminatory requirement, e.g. an unjustified gender restriction (NFR-158; Q-DOM-08). */
  DISCRIMINATORY_REQUIREMENT,
  /** Politically sensitive content (NFR-159, NFR-161). */
  POLITICALLY_SENSITIVE_CONTENT,
  /** Conflicts with Palestinian labour law (NFR-118). */
  LABOR_LAW_VIOLATION,
  /** Any other violation of platform policy (FR-45 "violate platform policies"; US-57 AC2). */
  POLICY_VIOLATION
}
