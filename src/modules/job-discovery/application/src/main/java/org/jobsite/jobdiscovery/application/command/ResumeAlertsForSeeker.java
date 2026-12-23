package org.jobsite.jobdiscovery.application.command;

import java.time.Instant;
import org.jobsite.buildingblocks.application.Command;
import org.jobsite.buildingblocks.sharedkernel.JobSeekerId;

/** #48: resumes the alerts of a reactivated seeker; returns how many saved searches changed. */
public record ResumeAlertsForSeeker(JobSeekerId seeker, Instant eventAt)
    implements Command<Integer> {}
