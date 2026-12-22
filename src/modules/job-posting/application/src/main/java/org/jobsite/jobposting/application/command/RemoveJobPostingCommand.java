package org.jobsite.jobposting.application.command;

import org.jobsite.buildingblocks.application.Command;
import org.jobsite.buildingblocks.sharedkernel.AdminId;
import org.jobsite.buildingblocks.sharedkernel.JobPostingId;

public record RemoveJobPostingCommand(AdminId adminId, JobPostingId id, String reason)
    implements Command<Void> {}
