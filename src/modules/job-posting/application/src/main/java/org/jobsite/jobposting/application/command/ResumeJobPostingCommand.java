package org.jobsite.jobposting.application.command;

import org.jobsite.buildingblocks.application.Command;
import org.jobsite.buildingblocks.sharedkernel.Actor;
import org.jobsite.buildingblocks.sharedkernel.JobPostingId;

public record ResumeJobPostingCommand(Actor actor, JobPostingId id) implements Command<Void> {}
