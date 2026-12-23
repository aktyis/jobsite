package org.jobsite.matching.domain.model;

import java.util.Set;
import org.jobsite.buildingblocks.domain.ValueObject;
import org.jobsite.buildingblocks.sharedkernel.EducationLevel;
import org.jobsite.buildingblocks.sharedkernel.Location;
import org.jobsite.buildingblocks.sharedkernel.SalaryRange;
import org.jobsite.buildingblocks.sharedkernel.TrainingProgramCode;
import org.jobsite.buildingblocks.sharedkernel.WorkArrangement;

/**
 * MR's copy of a seeker profile. No gender component, by design (INV-BC11-19). A null {@code
 * experience} / {@code educationLevel} / {@code salaryExpectation} means unknown, never zero.
 */
public record SeekerMatchingProfile(
    Set<WeightedSkill> skills,
    EducationLevel educationLevel,
    Set<TrainingProgramCode> trainingPrograms,
    ExperienceSummary experience,
    Set<Location> locations,
    SalaryRange salaryExpectation,
    Set<WorkArrangement> workArrangements)
    implements ValueObject {

  public SeekerMatchingProfile {
    skills = skills == null ? Set.of() : Set.copyOf(skills);
    trainingPrograms = trainingPrograms == null ? Set.of() : Set.copyOf(trainingPrograms);
    locations = locations == null ? Set.of() : Set.copyOf(locations);
    workArrangements = workArrangements == null ? Set.of() : Set.copyOf(workArrangements);
  }
}
