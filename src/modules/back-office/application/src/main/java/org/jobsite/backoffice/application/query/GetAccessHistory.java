package org.jobsite.backoffice.application.query;

import java.util.List;
import org.jobsite.backoffice.domain.model.AccessHistoryItem;
import org.jobsite.buildingblocks.application.Query;
import org.jobsite.buildingblocks.sharedkernel.Actor;
import org.jobsite.buildingblocks.sharedkernel.UserAccountId;

/** Recent access history of an account. */
public record GetAccessHistory(UserAccountId userAccountId, int limit, Actor actor)
    implements Query<List<AccessHistoryItem>> {}
