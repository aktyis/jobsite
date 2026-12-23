package org.jobsite.activitytracking.application.query;

import java.time.Instant;
import org.jobsite.activitytracking.domain.model.ActivityType;
import org.jobsite.buildingblocks.application.Query;

/** Number of activities of the type in {@code [from, to]}. */
public record CountByTypeQuery(ActivityType type, Instant from, Instant to)
    implements Query<Long> {}
