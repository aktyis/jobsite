package org.jobsite.activitytracking.application.command;

import java.util.Map;
import java.util.UUID;
import org.jobsite.activitytracking.contracts.api.PurgeRunView;
import org.jobsite.activitytracking.domain.model.ActivityType;
import org.jobsite.buildingblocks.application.Command;

/** Marks the run FAILED; earlier batches stay committed. */
public record FailPurgeRunCommand(UUID runId, Map<ActivityType, Long> deletedCounts, String error)
    implements Command<PurgeRunView> {}
