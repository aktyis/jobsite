package org.jobsite.backoffice.domain.policy;

/** The access groups of package 6: who may use which part of the back office. */
public enum AdminArea {
  /** Verification queue and decisions: VERIFICATION_OFFICER or ADMIN. */
  VERIFICATION,
  /** Everything else: ADMIN only. */
  ADMIN_ONLY,
  /** Matching policy: MATCHING_POLICY_OWNER or ADMIN. */
  MATCHING_POLICY
}
