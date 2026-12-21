package org.jobsite.jobseekerprofile.application.query;

import java.util.List;
import org.jobsite.buildingblocks.sharedkernel.JobSeekerId;
import org.jobsite.jobseekerprofile.contracts.api.EducationDto;
import org.jobsite.jobseekerprofile.contracts.api.ExperienceDto;
import org.jobsite.jobseekerprofile.contracts.api.LocationDto;
import org.jobsite.jobseekerprofile.contracts.api.SkillDto;
import org.jobsite.jobseekerprofile.contracts.api.TrainingDto;

/** What employers see (INV-07): the seeker's field visibility; never gender. */
public record EmployerFacingProfileDto(
    JobSeekerId jobSeekerId,
    String firstName,
    String lastName,
    String email,
    String mobile,
    List<EducationDto> education,
    List<ExperienceDto> experience,
    List<SkillDto> skills,
    List<TrainingDto> training,
    String bio,
    String personalStatement,
    List<MyProfileDto.Link> socialLinks,
    LocationDto location) {}
