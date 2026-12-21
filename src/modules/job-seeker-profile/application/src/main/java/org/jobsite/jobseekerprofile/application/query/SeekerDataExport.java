package org.jobsite.jobseekerprofile.application.query;

import org.jobsite.buildingblocks.sharedkernel.JobSeekerId;
import org.jobsite.jobseekerprofile.domain.model.Gender;

/** All personal data of the seeker (US-16 AC4). */
public record SeekerDataExport(
    JobSeekerId jobSeekerId,
    String firstName,
    String lastName,
    String email,
    String mobile,
    Gender gender,
    MyProfileDto profile) {}
