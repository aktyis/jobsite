package org.jobsite.jobposting.application.command;

import org.jobsite.buildingblocks.application.Command;
import org.jobsite.buildingblocks.sharedkernel.AdminId;
import org.jobsite.buildingblocks.sharedkernel.JobPostingId;

public record ReinstateJobPostingCommand(AdminId adminId, JobPostingId id)
    implements Command<Void> {}
