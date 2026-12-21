package org.jobsite.jobseekerprofile.application.query;

import org.jobsite.buildingblocks.application.Query;
import org.jobsite.buildingblocks.sharedkernel.JobSeekerId;

/** The seeker's deletion process status. */
public record GetAccountDeletionStatusQuery(JobSeekerId jobSeekerId)
    implements Query<AccountDeletionStatusDto> {}
