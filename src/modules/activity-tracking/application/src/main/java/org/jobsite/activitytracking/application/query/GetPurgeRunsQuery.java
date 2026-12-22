package org.jobsite.activitytracking.application.query;

import java.util.List;
import org.jobsite.activitytracking.contracts.api.PurgeRunView;
import org.jobsite.buildingblocks.application.Query;

/** The most recent purge runs; {@code limit} is 1 to 500. */
public record GetPurgeRunsQuery(int limit) implements Query<List<PurgeRunView>> {}
