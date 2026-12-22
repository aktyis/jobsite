package org.jobsite.matching.application.query;

import org.jobsite.buildingblocks.application.Query;
import org.jobsite.buildingblocks.contracts.Page;
import org.jobsite.buildingblocks.sharedkernel.Actor;

/** The visible members of the employer's talent pool. */
public record GetTalentPool(Actor actor, int page, int size)
    implements Query<Page<CandidateCardView>> {}
