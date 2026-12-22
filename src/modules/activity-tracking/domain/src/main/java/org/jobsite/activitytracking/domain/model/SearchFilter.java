package org.jobsite.activitytracking.domain.model;

import java.util.Set;

/**
 * The part of a job search BC-10 may look at (Q-BC10-P11): the keywords and filter codes. Salary,
 * dates, trainings and experience are not carried over from the source event.
 */
public record SearchFilter(
    String keywords,
    Set<String> contractTypes,
    Set<String> skills,
    Set<String> sectors,
    String educationLevel,
    String postedWithin,
    Set<String> governorates,
    Set<String> localities) {

  public SearchFilter {
    contractTypes = contractTypes == null ? Set.of() : Set.copyOf(contractTypes);
    skills = skills == null ? Set.of() : Set.copyOf(skills);
    sectors = sectors == null ? Set.of() : Set.copyOf(sectors);
    governorates = governorates == null ? Set.of() : Set.copyOf(governorates);
    localities = localities == null ? Set.of() : Set.copyOf(localities);
  }
}
