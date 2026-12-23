package org.jobsite.jobseekerprofile.domain.model;

import java.util.Set;
import org.jobsite.buildingblocks.sharedkernel.ContractType;
import org.jobsite.buildingblocks.sharedkernel.Location;
import org.jobsite.buildingblocks.sharedkernel.WorkArrangement;

/** Job preferences, replaced as a whole; every part optional (US-14 AC3). */
public record JobPreference(
    Set<ContractType> jobTypes,
    Set<String> industryCodes,
    Set<Location> locations,
    SalaryRange salaryRange,
    Set<WorkArrangement> workArrangements) {

  public JobPreference {
    jobTypes = jobTypes == null ? Set.of() : Set.copyOf(jobTypes);
    industryCodes = industryCodes == null ? Set.of() : Set.copyOf(industryCodes);
    locations = locations == null ? Set.of() : Set.copyOf(locations);
    workArrangements = workArrangements == null ? Set.of() : Set.copyOf(workArrangements);
  }

  public static JobPreference empty() {
    return new JobPreference(Set.of(), Set.of(), Set.of(), null, Set.of());
  }

  public boolean isEmpty() {
    return jobTypes.isEmpty()
        && industryCodes.isEmpty()
        && locations.isEmpty()
        && salaryRange == null
        && workArrangements.isEmpty();
  }
}
