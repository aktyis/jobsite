package org.jobsite.matching.application.query;

import org.jobsite.buildingblocks.application.Query;
import org.jobsite.buildingblocks.contracts.Page;
import org.jobsite.buildingblocks.sharedkernel.Actor;

/** The ranked jobs of the acting seeker (empty when inactive). */
public record GetJobRecommendations(Actor actor, int page, int size)
    implements Query<Page<RecommendedJobItem>> {}
