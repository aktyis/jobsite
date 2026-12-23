package org.jobsite.activitytracking.application.query;

import java.time.Instant;
import org.jobsite.activitytracking.domain.model.ActivityType;
import org.jobsite.activitytracking.domain.model.TargetType;
import org.jobsite.buildingblocks.application.Query;

/** Number of activities of the type on one target in {@code [from, to]}. */
public record CountByTypeAndTargetQuery(
    ActivityType type, TargetType targetType, String targetId, Instant from, Instant to)
    implements Query<Long> {}
