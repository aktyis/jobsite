package org.jobsite.matching.application.command;

import org.jobsite.buildingblocks.application.Command;
import org.jobsite.buildingblocks.sharedkernel.JobPostingId;
import org.jobsite.buildingblocks.sharedkernel.JobSeekerId;

/**
 * One chunk (at most the chunk size) of the matches of a seeker; {@code after} is the job cursor
 * (null = start).
 */
public record RecalculateMatchesForSeeker(JobSeekerId id, JobPostingId after)
    implements Command<RecalculationChunk> {}
