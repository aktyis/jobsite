package org.jobsite.jobdiscovery.application.command;

import org.jobsite.buildingblocks.application.Command;
import org.jobsite.buildingblocks.sharedkernel.JobPostingId;
import org.jobsite.buildingblocks.sharedkernel.JobSeekerId;
import org.jobsite.jobdiscovery.domain.model.ToggleResult;

/** US-07: adds the job to the Interested List or removes it. */
public record ToggleSavedJob(JobSeekerId seeker, JobPostingId job)
    implements Command<ToggleResult> {}
