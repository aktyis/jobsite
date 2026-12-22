package org.jobsite.matching.contracts.api;

import java.math.BigDecimal;
import java.util.List;
import java.util.Map;
import org.jobsite.buildingblocks.contracts.StaffOnly;
import org.jobsite.buildingblocks.domain.Result;
import org.jobsite.buildingblocks.sharedkernel.AdminId;

/**
 * Synchronous, used only by BC-14 Back-Office (US-59; EM §6 "adjust weights", XR-20). BC-14
 * enforces role MATCHING_POLICY_OWNER + MFA; BC-11 re-checks through {@code CurrentUser}
 * (INV-BC11-32). Both commands run through {@code CommandBus.send} (K-47, G-XQ-20).
 */
@StaffOnly
public interface MatchingPolicyAdminApi {

  /**
   * Adjusts the weights and threshold.
   *
   * @param weights weight per criterion name; an unknown key fails with MATCHING_INVALID_WEIGHTS
   * @param threshold the new match threshold
   * @param reason the reason for the change
   * @param changedBy the acting administrator
   * @return the new version number; failures MATCHING_INVALID_WEIGHTS, MATCHING_INVALID_THRESHOLD,
   *     MATCHING_REASON_REQUIRED (VALIDATION), COMMON_FORBIDDEN
   */
  Result<Integer> adjust(
      Map<String, BigDecimal> weights, int threshold, String reason, AdminId changedBy);

  /**
   * Rolls back to an earlier version.
   *
   * @param toVersion the version to restore
   * @param reason the reason for the rollback
   * @param changedBy the acting administrator
   * @return the new version number; failures MATCHING_POLICY_VERSION_NOT_FOUND (NOT_FOUND),
   *     MATCHING_ROLLBACK_TARGET_ACTIVE (CONFLICT), MATCHING_REASON_REQUIRED, COMMON_FORBIDDEN
   */
  Result<Integer> rollBack(int toVersion, String reason, AdminId changedBy);

  /** The active policy. */
  MatchingPolicyView activePolicy();

  /** Every policy version, newest first. */
  List<MatchingPolicyView> history();
}
