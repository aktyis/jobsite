package org.jobsite.backoffice.application.query;

import org.jobsite.backoffice.domain.model.AccountSummary;
import org.jobsite.buildingblocks.application.Query;
import org.jobsite.buildingblocks.contracts.Page;
import org.jobsite.buildingblocks.sharedkernel.Actor;

/** Job seeker accounts. */
public record SearchJobSeekers(String status, int page, int size, Actor actor)
    implements Query<Page<AccountSummary>> {}
