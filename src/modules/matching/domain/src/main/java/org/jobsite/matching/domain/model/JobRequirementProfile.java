package org.jobsite.matching.domain.model;

import java.util.Set;
import org.jobsite.buildingblocks.domain.ValueObject;
import org.jobsite.buildingblocks.sharedkernel.EducationLevel;
import org.jobsite.buildingblocks.sharedkernel.ExperienceRange;
import org.jobsite.buildingblocks.sharedkernel.Location;
import org.jobsite.buildingblocks.sharedkernel.OccupationCode;
import org.jobsite.buildingblocks.sharedkernel.SalaryRange;
import org.jobsite.buildingblocks.sharedkernel.TrainingProgramCode;
import org.jobsite.buildingblocks.sharedkernel.WorkArrangement;

/** MR's copy of a job's requirements. {@code genderRequirement} is display-only (G-HQ-05). */
public record JobRequirementProfile(
    OccupationCode occupation,
    Set<WeightedSkill> requiredSkills,
    EducationLevel educationLevel,
    Set<TrainingProgramCode> trainingPrograms,
    ExperienceRange experienceRange,
    Location location,
    WorkArrangement workArrangement,
    SalaryRange salaryRange,
    GenderRequirement genderRequirement)
    implements ValueObject {

  public JobRequirementProfile {
    requiredSkills = requiredSkills == null ? Set.of() : Set.copyOf(requiredSkills);
    trainingPrograms = trainingPrograms == null ? Set.of() : Set.copyOf(trainingPrograms);
  }
}
