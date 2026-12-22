package org.jobsite.matching.application.command;

import java.time.Instant;
import org.jobsite.buildingblocks.application.Command;
import org.jobsite.buildingblocks.sharedkernel.JobSeekerId;

/** #47. */
public record ChangeBehaviorConsent(JobSeekerId id, boolean consentGiven, Instant changedAt)
    implements Command<Void> {}
