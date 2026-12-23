package org.jobsite.jobdiscovery.application.command;

import java.time.Instant;
import org.jobsite.buildingblocks.application.Command;
import org.jobsite.buildingblocks.sharedkernel.JobSeekerId;

/** #9: suspends the alerts of a deactivated seeker; returns how many saved searches changed. */
public record SuspendAlertsForSeeker(JobSeekerId seeker, Instant eventAt)
    implements Command<Integer> {}
