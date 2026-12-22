package org.jobsite.matching.application.command;

import java.math.BigDecimal;
import java.util.Map;
import org.jobsite.buildingblocks.application.Command;
import org.jobsite.buildingblocks.sharedkernel.AdminId;
import org.jobsite.matching.domain.model.MatchingCriterion;
import org.jobsite.matching.domain.model.PolicyVersionNumber;

/** A new policy version (MATCHING_POLICY_OWNER, re-checked by the facade). */
public record AdjustMatchingPolicy(
    Map<MatchingCriterion, BigDecimal> weights, int threshold, String reason, AdminId changedBy)
    implements Command<PolicyVersionNumber> {}
