package org.jobsite.cvjobanalysis.application.query;

import org.jobsite.buildingblocks.application.Query;
import org.jobsite.buildingblocks.sharedkernel.JobSeekerId;
import org.jobsite.cvjobanalysis.contracts.api.SeekerMatchingProfileView;

/** The current Seeker Matching Profile (PROFILE_NOT_FOUND when there is none). */
public record GetSeekerMatchingProfile(JobSeekerId jobSeekerId)
    implements Query<SeekerMatchingProfileView> {}
