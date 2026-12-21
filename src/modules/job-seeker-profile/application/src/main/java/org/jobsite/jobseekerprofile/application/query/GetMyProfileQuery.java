package org.jobsite.jobseekerprofile.application.query;

import org.jobsite.buildingblocks.application.Query;
import org.jobsite.buildingblocks.sharedkernel.JobSeekerId;

/** The owner's full profile. */
public record GetMyProfileQuery(JobSeekerId jobSeekerId) implements Query<MyProfileDto> {}
