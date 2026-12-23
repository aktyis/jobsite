package org.jobsite.matching.domain.policy;

import java.math.BigDecimal;
import java.util.Set;
import java.util.stream.Collectors;
import org.jobsite.buildingblocks.sharedkernel.Location;
import org.jobsite.buildingblocks.sharedkernel.SalaryRange;
import org.jobsite.buildingblocks.sharedkernel.WorkArrangement;
import org.jobsite.matching.domain.model.JobPreference;
import org.jobsite.matching.domain.model.JobRequirementProfile;

/**
 * Ranking boost for satisfied preferences: +5 per satisfied non-empty part. Never negative, never a
 * filter, never part of the percentage (INV-BC11-21).
 */
public final class PreferenceConstraintPolicy {

  public static final int BOOST_PER_PART = 5;

  private PreferenceConstraintPolicy() {}

  public static int preferenceBoost(JobPreference p, JobRequirementProfile j) {
    if (p == null) {
      return 0;
    }
    int boost = 0;
    if (locationSatisfied(p, j)) {
      boost += BOOST_PER_PART;
    }
    if (salarySatisfied(p, j)) {
      boost += BOOST_PER_PART;
    }
    if (arrangementSatisfied(p, j)) {
      boost += BOOST_PER_PART;
    }
    return boost;
  }

  private static boolean locationSatisfied(JobPreference p, JobRequirementProfile j) {
    if (p.locations().isEmpty()) {
      return false;
    }
    Set<String> governorates =
        p.locations().stream().map(Location::governorateCode).collect(Collectors.toSet());
    boolean sameGovernorate =
        j.location() != null && governorates.contains(j.location().governorateCode());
    boolean online =
        j.workArrangement() == WorkArrangement.ONLINE
            && p.workArrangements().contains(WorkArrangement.ONLINE);
    return sameGovernorate || online;
  }

  private static boolean salarySatisfied(JobPreference p, JobRequirementProfile j) {
    SalaryRange mine = p.salaryRange();
    SalaryRange theirs = j.salaryRange();
    if (mine == null || theirs == null || !mine.currency().equals(theirs.currency())) {
      return false;
    }
    return atMost(mine.min(), theirs.max()) && atMost(theirs.min(), mine.max());
  }

  /** {@code low <= high} where a null bound is open. */
  private static boolean atMost(BigDecimal low, BigDecimal high) {
    return low == null || high == null || low.compareTo(high) <= 0;
  }

  private static boolean arrangementSatisfied(JobPreference p, JobRequirementProfile j) {
    return !p.workArrangements().isEmpty()
        && j.workArrangement() != null
        && p.workArrangements().contains(j.workArrangement());
  }
}
