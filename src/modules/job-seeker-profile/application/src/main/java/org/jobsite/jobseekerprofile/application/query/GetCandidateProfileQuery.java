package org.jobsite.jobseekerprofile.application.query;

import org.jobsite.buildingblocks.application.Query;
import org.jobsite.buildingblocks.sharedkernel.Actor;
import org.jobsite.buildingblocks.sharedkernel.JobSeekerId;

/** The employer-facing profile (US-17, INV-07). */
public record GetCandidateProfileQuery(JobSeekerId jobSeekerId, Actor requester)
    implements Query<EmployerFacingProfileDto> {}
