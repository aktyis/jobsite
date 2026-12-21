package org.jobsite.jobseekerprofile.domain.model;

import java.time.YearMonth;
import org.jobsite.buildingblocks.sharedkernel.OccupationCode;

/** A work experience entry ({@code to == null} = current). */
public record WorkExperienceEntry(
    ExperienceEntryId id,
    String company,
    OccupationCode occupation,
    String roleTitle,
    YearMonth from,
    YearMonth to) {}
