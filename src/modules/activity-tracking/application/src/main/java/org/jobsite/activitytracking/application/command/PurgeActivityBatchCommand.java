package org.jobsite.activitytracking.application.command;

import java.time.Instant;
import org.jobsite.activitytracking.domain.model.ActivityType;
import org.jobsite.buildingblocks.application.Command;

/** Deletes one batch of expired records of a type; returns how many were deleted. */
public record PurgeActivityBatchCommand(ActivityType type, Instant cutoff, int limit)
    implements Command<Integer> {}
