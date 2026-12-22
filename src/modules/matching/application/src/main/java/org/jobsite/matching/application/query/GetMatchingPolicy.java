package org.jobsite.matching.application.query;

import org.jobsite.buildingblocks.application.Query;
import org.jobsite.matching.contracts.api.MatchingPolicyView;

/** The active policy version. */
public record GetMatchingPolicy() implements Query<MatchingPolicyView> {}
