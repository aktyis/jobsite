package org.jobsite.matching.application.command;

import java.time.Instant;
import org.jobsite.buildingblocks.application.Command;
import org.jobsite.buildingblocks.sharedkernel.JobPostingId;
import org.jobsite.buildingblocks.sharedkernel.JobSeekerId;

/** #37. */
public record RecordBehaviorSignal(
    JobSeekerId seeker, JobPostingId job, String signalType, double weight, Instant at)
    implements Command<Boolean> {}
