package org.jobsite.jobseekerprofile.application.query;

import java.util.Optional;
import org.jobsite.buildingblocks.application.Query;
import org.jobsite.buildingblocks.sharedkernel.JobSeekerId;
import org.jobsite.jobseekerprofile.contracts.api.JobSeekerAccountSummary;

/** Backs JobSeekerAdminReader.findAccount. */
public record FindJobSeekerAccountQuery(JobSeekerId jobSeekerId)
    implements Query<Optional<JobSeekerAccountSummary>> {}
