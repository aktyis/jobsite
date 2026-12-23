package org.jobsite.jobdiscovery.domain.model;

import java.time.LocalDate;
import java.util.Set;
import org.jobsite.buildingblocks.domain.ValueObject;
import org.jobsite.buildingblocks.sharedkernel.ContractType;
import org.jobsite.buildingblocks.sharedkernel.EducationLevel;
import org.jobsite.buildingblocks.sharedkernel.ExperienceRange;
import org.jobsite.buildingblocks.sharedkernel.Location;
import org.jobsite.buildingblocks.sharedkernel.SalaryRange;
import org.jobsite.buildingblocks.sharedkernel.SkillCode;
import org.jobsite.buildingblocks.sharedkernel.TrainingProgramCode;

/**
 * Keywords and filters of a job search (package 5.5). Any component may be {@code null}; the sets
 * are normalised to immutable (possibly empty) sets.
 */
public record SearchCriteria(
    String keywords,
    Set<Location> locations,
    SalaryRange salaryRange,
    Set<ContractType> contractTypes,
    PostedWithin postedWithin,
    LocalDate deadlineBefore,
    Set<SkillCode> skills,
    EducationLevel educationLevel,
    Set<TrainingProgramCode> trainings,
    ExperienceRange experienceRange,
    Set<String> sectors)
    implements ValueObject {

  public SearchCriteria {
    locations = locations == null ? Set.of() : Set.copyOf(locations);
    contractTypes = contractTypes == null ? Set.of() : Set.copyOf(contractTypes);
    skills = skills == null ? Set.of() : Set.copyOf(skills);
    trainings = trainings == null ? Set.of() : Set.copyOf(trainings);
    sectors = sectors == null ? Set.of() : Set.copyOf(sectors);
  }

  /** True when no keyword and no filter is given. */
  public boolean isEmpty() {
    return keywords == null
        && locations.isEmpty()
        && salaryRange == null
        && contractTypes.isEmpty()
        && postedWithin == null
        && deadlineBefore == null
        && skills.isEmpty()
        && educationLevel == null
        && trainings.isEmpty()
        && experienceRange == null
        && sectors.isEmpty();
  }

  /** The same criteria with other keywords. */
  public SearchCriteria withKeywords(String other) {
    return new SearchCriteria(
        other,
        locations,
        salaryRange,
        contractTypes,
        postedWithin,
        deadlineBefore,
        skills,
        educationLevel,
        trainings,
        experienceRange,
        sectors);
  }

  /** The same criteria with another education level. */
  public SearchCriteria withEducationLevel(EducationLevel other) {
    return new SearchCriteria(
        keywords,
        locations,
        salaryRange,
        contractTypes,
        postedWithin,
        deadlineBefore,
        skills,
        other,
        trainings,
        experienceRange,
        sectors);
  }
}
