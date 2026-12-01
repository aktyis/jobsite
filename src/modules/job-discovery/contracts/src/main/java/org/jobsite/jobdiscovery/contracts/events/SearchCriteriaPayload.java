package org.jobsite.jobdiscovery.contracts.events;

import java.time.LocalDate;
import java.util.Set;
import org.jobsite.buildingblocks.sharedkernel.ExperienceRange;
import org.jobsite.buildingblocks.sharedkernel.Location;
import org.jobsite.buildingblocks.sharedkernel.SalaryRange;

/**
 * Search criteria inside {@link JobSearched} (#29). Mirrors the BC-12 {@code SearchCriteria} value
 * object with codes and enum values as {@code String}s (BC-12 §8.1). Every field is optional; a
 * {@code null} set becomes an empty set. Contains no personal data.
 *
 * @param keywords the free-text query as typed (≤ 200 chars), or {@code null}
 * @param locations governorate / locality codes (kernel {@link Location})
 * @param salaryRange the salary filter, or {@code null}
 * @param contractTypes {@code ContractType} names
 * @param postedWithin {@code LAST_24_HOURS}, {@code LAST_7_DAYS}, {@code LAST_30_DAYS} or {@code
 *     null}
 * @param deadlineBefore deadline filter, or {@code null}
 * @param skills taxonomy skill codes
 * @param educationLevel education level code, or {@code null}
 * @param trainings training program codes (validated, not applied in Phase 1, G-XQ-28)
 * @param experienceRange the experience filter, or {@code null}
 * @param sectors industry reference codes
 */
public record SearchCriteriaPayload(
    String keywords,
    Set<Location> locations,
    SalaryRange salaryRange,
    Set<String> contractTypes,
    String postedWithin,
    LocalDate deadlineBefore,
    Set<String> skills,
    String educationLevel,
    Set<String> trainings,
    ExperienceRange experienceRange,
    Set<String> sectors) {

  /** Copies the sets; {@code null} becomes an empty set. */
  public SearchCriteriaPayload {
    locations = copy(locations);
    contractTypes = copy(contractTypes);
    skills = copy(skills);
    trainings = copy(trainings);
    sectors = copy(sectors);
  }

  private static <T> Set<T> copy(Set<T> values) {
    return values == null ? Set.of() : Set.copyOf(values);
  }
}
