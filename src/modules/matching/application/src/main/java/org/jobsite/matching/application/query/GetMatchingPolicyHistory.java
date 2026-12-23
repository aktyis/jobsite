package org.jobsite.matching.application.query;

import java.util.List;
import org.jobsite.buildingblocks.application.Query;
import org.jobsite.matching.contracts.api.MatchingPolicyView;

/** All policy versions, newest first. */
public record GetMatchingPolicyHistory() implements Query<List<MatchingPolicyView>> {}
