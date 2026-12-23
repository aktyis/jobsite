package org.jobsite.jobdiscovery.application.command;

import org.jobsite.buildingblocks.application.Command;
import org.jobsite.buildingblocks.sharedkernel.JobPostingId;
import org.jobsite.jobdiscovery.domain.model.Viewer;

/** #30: records that a job detail page was opened. */
public record RecordJobViewed(Viewer viewer, JobPostingId job) implements Command<Void> {}
