package org.jobsite.matching.application.command;

import org.jobsite.buildingblocks.application.Command;
import org.jobsite.buildingblocks.sharedkernel.JobPostingId;
import org.jobsite.buildingblocks.sharedkernel.JobSeekerId;

/** One chunk of the matches of a job; {@code after} is the seeker cursor (null = start). */
public record RecalculateCandidatesForJob(JobPostingId id, JobSeekerId after)
    implements Command<RecalculationChunk> {}
