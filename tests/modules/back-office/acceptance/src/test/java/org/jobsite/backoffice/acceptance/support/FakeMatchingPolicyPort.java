package org.jobsite.backoffice.acceptance.support;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import org.jobsite.backoffice.domain.model.MatchingFactor;
import org.jobsite.backoffice.domain.model.MatchingPolicySummary;
import org.jobsite.backoffice.domain.port.MatchingPolicyPort;
import org.jobsite.buildingblocks.domain.Result;
import org.jobsite.buildingblocks.sharedkernel.AdminId;

/**
 * BC-11 {@code MatchingPolicyAdminApi} as seen by BC-14: {@code adjust} returns 7, {@code rollBack}
 * 9.
 */
public final class FakeMatchingPolicyPort extends FakePort implements MatchingPolicyPort {

  public static final int ADJUST_VERSION = 7;
  public static final int ROLLBACK_VERSION = 9;

  private MatchingPolicySummary active =
      new MatchingPolicySummary(
          3,
          "ACTIVE",
          weights("0.25", "0.20", "0.10", "0.15", "0.20", "0.10"),
          50,
          "initial",
          Instant.parse("2026-11-01T08:00:00Z"));

  FakeMatchingPolicyPort(CallLog log) {
    super("matchingPolicy", log);
  }

  /**
   * Weights keyed by factor, in the order SKILLS, EDUCATION, TRAINING, LOCATION, EXPERIENCE,
   * SALARY.
   */
  public static Map<MatchingFactor, BigDecimal> weights(String... values) {
    MatchingFactor[] factors = MatchingFactor.values();
    Map<MatchingFactor, BigDecimal> map = new java.util.EnumMap<>(MatchingFactor.class);
    for (int i = 0; i < factors.length; i++) {
      map.put(factors[i], new BigDecimal(values[i]));
    }
    return map;
  }

  public MatchingPolicySummary active() {
    return active;
  }

  @Override
  public Result<Integer> adjust(
      Map<MatchingFactor, BigDecimal> weights, int threshold, String reason, AdminId admin) {
    return call("adjust", "*", () -> ADJUST_VERSION, weights, threshold, reason, admin);
  }

  @Override
  public Result<Integer> rollBack(int toVersion, String reason, AdminId admin) {
    return call("rollBack", toVersion, () -> ROLLBACK_VERSION, toVersion, reason, admin);
  }

  @Override
  public Result<MatchingPolicySummary> activePolicy() {
    return call("activePolicy", "*", () -> active);
  }

  @Override
  public Result<List<MatchingPolicySummary>> history() {
    return call("history", "*", () -> List.of(active));
  }
}
