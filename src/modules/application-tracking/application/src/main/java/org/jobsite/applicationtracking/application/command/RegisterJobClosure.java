package org.jobsite.applicationtracking.application.command;

import java.time.Instant;
import org.jobsite.applicationtracking.domain.model.ClosureReason;
import org.jobsite.buildingblocks.application.Command;
import org.jobsite.buildingblocks.sharedkernel.JobPostingId;

/** #26 and #28: the open applications of the job are to be closed. */
public record RegisterJobClosure(
    JobPostingId jobPostingId, ClosureReason reason, Instant requestedAt)
    implements Command<Void> {}
