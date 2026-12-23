package org.jobsite.backoffice.application.query;

import org.jobsite.buildingblocks.application.Query;
import org.jobsite.buildingblocks.sharedkernel.Actor;

/** Active matching policy and history. */
public record GetMatchingPolicy(Actor actor) implements Query<MatchingPolicyOverview> {}
