package org.jobsite.activitytracking.application.command;

import java.util.UUID;
import org.jobsite.buildingblocks.application.Command;

/** Starts a retention purge run at the clock's now; returns the run id. */
public record StartPurgeRunCommand() implements Command<UUID> {}
