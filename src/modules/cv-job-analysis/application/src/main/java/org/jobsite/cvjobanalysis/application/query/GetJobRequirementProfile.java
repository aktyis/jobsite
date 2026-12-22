package org.jobsite.cvjobanalysis.application.query;

import org.jobsite.buildingblocks.application.Query;
import org.jobsite.buildingblocks.sharedkernel.JobPostingId;
import org.jobsite.cvjobanalysis.contracts.api.JobRequirementProfileView;

/** The current Job Requirement Profile (PROFILE_NOT_FOUND when there is none). */
public record GetJobRequirementProfile(JobPostingId jobPostingId)
    implements Query<JobRequirementProfileView> {}
