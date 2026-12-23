package org.jobsite.applicationtracking.application.command;

import java.time.Instant;
import org.jobsite.buildingblocks.application.Command;
import org.jobsite.buildingblocks.sharedkernel.JobSeekerId;

/** #8: anonymises every application of the seeker; the value is the number anonymised. */
public record PurgeApplicantData(JobSeekerId jobSeekerId, Instant requestedAt)
    implements Command<Integer> {}
