package org.jobsite.matching.application.command;

import java.util.Optional;
import org.jobsite.buildingblocks.application.Command;
import org.jobsite.buildingblocks.sharedkernel.JobSeekerId;

/**
 * One batch of the ALL task: a SEEKER task for each seeker after the cursor; the result is the next
 * cursor.
 */
public record EnqueueSeekerRecalculations(JobSeekerId after, int limit)
    implements Command<Optional<JobSeekerId>> {}
