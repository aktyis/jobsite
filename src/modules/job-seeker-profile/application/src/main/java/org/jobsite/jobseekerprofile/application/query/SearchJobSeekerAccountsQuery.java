package org.jobsite.jobseekerprofile.application.query;

import org.jobsite.buildingblocks.application.Query;
import org.jobsite.buildingblocks.contracts.Page;
import org.jobsite.jobseekerprofile.contracts.api.JobSeekerAccountSummary;
import org.jobsite.jobseekerprofile.domain.model.AccountStatus;

/** Backs JobSeekerAdminReader.search. */
public record SearchJobSeekerAccountsQuery(AccountStatus accountStatus, int page, int size)
    implements Query<Page<JobSeekerAccountSummary>> {}
