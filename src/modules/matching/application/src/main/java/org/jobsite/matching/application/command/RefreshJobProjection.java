package org.jobsite.matching.application.command;

import org.jobsite.buildingblocks.application.Command;
import org.jobsite.buildingblocks.sharedkernel.JobPostingId;

/** #13: refresh the job projection from BC-09. */
public record RefreshJobProjection(JobPostingId id, int profileVersion) implements Command<Void> {}
