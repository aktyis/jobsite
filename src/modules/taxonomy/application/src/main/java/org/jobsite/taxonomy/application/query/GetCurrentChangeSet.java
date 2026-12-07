package org.jobsite.taxonomy.application.query;

import org.jobsite.buildingblocks.application.Query;
import org.jobsite.taxonomy.contracts.api.ChangeSetView;

/** The OPEN change set (BC-02 §10); without one, a view with no id and no proposals. */
public record GetCurrentChangeSet() implements Query<ChangeSetView> {}
