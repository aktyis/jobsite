package org.jobsite.jobseekerprofile.application.command;

import org.jobsite.buildingblocks.application.Command;
import org.jobsite.buildingblocks.sharedkernel.JobSeekerId;
import org.jobsite.jobseekerprofile.domain.model.JobPreference;

/** Replaces the job preferences (US-14). */
public record SetJobPreferencesCommand(JobSeekerId jobSeekerId, JobPreference preferences)
    implements Command<Void> {}
