package org.jobsite.backoffice.application.query;

import java.util.List;
import org.jobsite.backoffice.domain.model.MatchingPolicySummary;

/** Active matching policy and history. */
public record MatchingPolicyOverview(
    MatchingPolicySummary active, List<MatchingPolicySummary> history) {}
