package org.jobsite.jobseekerprofile.application.query;

import org.jobsite.buildingblocks.application.Query;
import org.jobsite.buildingblocks.sharedkernel.JobSeekerId;

/** Completeness percent and the next missing section (US-12). */
public record GetProfileCompletenessQuery(JobSeekerId jobSeekerId)
    implements Query<ProfileCompletenessDto> {}
