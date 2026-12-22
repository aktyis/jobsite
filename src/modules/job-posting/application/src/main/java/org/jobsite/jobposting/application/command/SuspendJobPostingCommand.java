package org.jobsite.jobposting.application.command;

import org.jobsite.buildingblocks.application.Command;
import org.jobsite.buildingblocks.sharedkernel.AdminId;
import org.jobsite.buildingblocks.sharedkernel.JobPostingId;
import org.jobsite.jobposting.contracts.events.JobSuspensionReason;

public record SuspendJobPostingCommand(
    AdminId adminId, JobPostingId id, JobSuspensionReason reasonCode, String note)
    implements Command<Void> {}
