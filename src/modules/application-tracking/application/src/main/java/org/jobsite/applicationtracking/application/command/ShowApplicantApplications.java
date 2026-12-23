package org.jobsite.applicationtracking.application.command;

import java.time.Instant;
import org.jobsite.buildingblocks.application.Command;
import org.jobsite.buildingblocks.sharedkernel.JobSeekerId;

/** #48: the seeker's applications are visible to employers again. */
public record ShowApplicantApplications(JobSeekerId jobSeekerId, Instant eventAt)
    implements Command<Void> {}
