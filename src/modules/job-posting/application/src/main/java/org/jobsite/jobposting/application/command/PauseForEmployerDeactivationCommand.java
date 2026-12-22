package org.jobsite.jobposting.application.command;

import org.jobsite.buildingblocks.application.Command;
import org.jobsite.buildingblocks.sharedkernel.JobPostingId;

public record PauseForEmployerDeactivationCommand(JobPostingId jobPostingId)
    implements Command<Void> {}
