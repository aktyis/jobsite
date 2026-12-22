package org.jobsite.matching.application.command;

import org.jobsite.buildingblocks.application.Command;
import org.jobsite.buildingblocks.sharedkernel.JobSeekerId;

/** #12: refresh the seeker projection from BC-09. */
public record RefreshSeekerProjection(JobSeekerId id, int profileVersion)
    implements Command<Void> {}
