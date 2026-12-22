package org.jobsite.matching.application.command;

import org.jobsite.buildingblocks.application.Command;
import org.jobsite.buildingblocks.sharedkernel.JobSeekerId;

/** #48; a no-op for an unknown or an already active seeker. */
public record ReactivateSeeker(JobSeekerId id) implements Command<Void> {}
