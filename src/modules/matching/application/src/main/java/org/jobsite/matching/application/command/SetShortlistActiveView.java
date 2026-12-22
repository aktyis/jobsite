package org.jobsite.matching.application.command;

import org.jobsite.buildingblocks.application.Command;
import org.jobsite.buildingblocks.sharedkernel.JobPostingId;

/** Brings the shortlist's active view in line with the job (false once archived). */
public record SetShortlistActiveView(JobPostingId id) implements Command<Void> {}
