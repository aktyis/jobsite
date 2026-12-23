package org.jobsite.matching.domain.model;

import java.util.Set;
import org.jobsite.buildingblocks.domain.ValueObject;
import org.jobsite.buildingblocks.sharedkernel.ContractType;
import org.jobsite.buildingblocks.sharedkernel.Location;
import org.jobsite.buildingblocks.sharedkernel.SalaryRange;
import org.jobsite.buildingblocks.sharedkernel.WorkArrangement;

/** A seeker's job preferences (#6); an empty part means no preference. */
public record JobPreference(
    Set<ContractType> jobTypes,
    Set<String> industryCodes,
    Set<Location> locations,
    SalaryRange salaryRange,
    Set<WorkArrangement> workArrangements)
    implements ValueObject {

  public JobPreference {
    jobTypes = jobTypes == null ? Set.of() : Set.copyOf(jobTypes);
    industryCodes = industryCodes == null ? Set.of() : Set.copyOf(industryCodes);
    locations = locations == null ? Set.of() : Set.copyOf(locations);
    workArrangements = workArrangements == null ? Set.of() : Set.copyOf(workArrangements);
  }
}
