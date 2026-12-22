package org.jobsite.matching.application.command;

import org.jobsite.buildingblocks.application.Command;
import org.jobsite.buildingblocks.sharedkernel.JobSeekerId;

/** #7: PUBLIC or PRIVATE. */
public record ChangeSeekerVisibility(JobSeekerId id, boolean visible) implements Command<Void> {}
