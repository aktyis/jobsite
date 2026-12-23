package org.jobsite.backoffice.domain.model;

/** Suspension reason code; the six values mirror BC-07 (the adapter maps by name). */
public enum ModerationReasonCode {
  INAPPROPRIATE_CONTENT,
  MISLEADING_OR_FRAUDULENT,
  DISCRIMINATORY_REQUIREMENT,
  POLITICALLY_SENSITIVE_CONTENT,
  LABOR_LAW_VIOLATION,
  POLICY_VIOLATION
}
