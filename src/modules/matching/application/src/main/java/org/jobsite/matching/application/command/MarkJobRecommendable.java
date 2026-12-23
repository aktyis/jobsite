package org.jobsite.matching.application.command;

import org.jobsite.buildingblocks.application.Command;
import org.jobsite.buildingblocks.sharedkernel.EmployerId;
import org.jobsite.buildingblocks.sharedkernel.JobPostingId;

/** #22: idempotent upsert; the employer is null for a partner job. */
public record MarkJobRecommendable(JobPostingId id, EmployerId employerId)
    implements Command<Void> {}
