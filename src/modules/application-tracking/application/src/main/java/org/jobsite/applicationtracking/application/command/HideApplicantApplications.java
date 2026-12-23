package org.jobsite.applicationtracking.application.command;

import java.time.Instant;
import org.jobsite.buildingblocks.application.Command;
import org.jobsite.buildingblocks.sharedkernel.JobSeekerId;

/** #9: the seeker's applications vanish from the employer views. */
public record HideApplicantApplications(JobSeekerId jobSeekerId, Instant eventAt)
    implements Command<Void> {}
