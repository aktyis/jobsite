package org.jobsite.matching.application.command;

import java.time.Instant;
import org.jobsite.buildingblocks.application.Command;
import org.jobsite.buildingblocks.sharedkernel.JobSeekerId;
import org.jobsite.matching.domain.model.JobPreference;

/** #6: apply the seeker's preferences (last writer wins). */
public record ApplyJobPreferences(JobSeekerId id, JobPreference preference, Instant changedAt)
    implements Command<Void> {}
