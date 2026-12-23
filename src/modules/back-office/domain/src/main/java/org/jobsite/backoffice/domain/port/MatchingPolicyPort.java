package org.jobsite.backoffice.domain.port;

import java.math.BigDecimal;
import java.util.List;
import java.util.Map;
import org.jobsite.backoffice.domain.model.MatchingFactor;
import org.jobsite.backoffice.domain.model.MatchingPolicySummary;
import org.jobsite.buildingblocks.domain.Result;
import org.jobsite.buildingblocks.sharedkernel.AdminId;

/** BC-11 matching policy administration. */
public interface MatchingPolicyPort {

  Result<Integer> adjust(
      Map<MatchingFactor, BigDecimal> weights, int threshold, String reason, AdminId admin);

  Result<Integer> rollBack(int toVersion, String reason, AdminId admin);

  Result<MatchingPolicySummary> activePolicy();

  Result<List<MatchingPolicySummary>> history();
}
