package org.jobsite.jobseekerprofile.application.query;

import java.util.List;
import org.jobsite.jobseekerprofile.contracts.api.EducationDto;
import org.jobsite.jobseekerprofile.contracts.api.ExperienceDto;
import org.jobsite.jobseekerprofile.contracts.api.LocationDto;
import org.jobsite.jobseekerprofile.contracts.api.SkillDto;
import org.jobsite.jobseekerprofile.contracts.api.TrainingDto;

/** The public page: only the fields the seeker chose; never gender (INV-10). */
public record PublicProfileDto(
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
