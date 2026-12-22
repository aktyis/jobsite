package org.jobsite.activitytracking.application.query;

import java.time.Instant;
import java.util.List;
import org.jobsite.activitytracking.contracts.api.TopSearch;
import org.jobsite.buildingblocks.application.Query;

/** The most frequent normalised search keywords in {@code [from, to]}. */
public record TopSearchesQuery(Instant from, Instant to, int limit)
    implements Query<List<TopSearch>> {}
