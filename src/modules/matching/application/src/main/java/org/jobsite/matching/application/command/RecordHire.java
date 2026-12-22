package org.jobsite.matching.application.command;

import java.time.Instant;
import java.util.UUID;
import org.jobsite.buildingblocks.application.Command;
import org.jobsite.buildingblocks.sharedkernel.JobPostingId;
import org.jobsite.buildingblocks.sharedkernel.JobSeekerId;

/** #42. */
public record RecordHire(UUID applicationId, JobSeekerId seeker, JobPostingId job, Instant hiredAt)
    implements Command<Void> {}
