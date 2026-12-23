package org.jobsite.jobdiscovery.contracts.events;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.Set;

/**
 * Search criteria inside {@link JobSearched} (#29). Mirrors the BC-12 {@code SearchCriteria} value
 * object with codes and enum values as {@code String}s and the kernel value objects ({@code
 * Location}, {@code SalaryRange}, {@code ExperienceRange}) flattened into payload fields, so a
 * consumer's deserialisation re-runs no domain rule (BC-12 §8.1, contracts review CX-08). Every
 * field is optional; a {@code null} collection becomes an empty one.
 *
 * <p>{@code keywords} is free text typed by the user. It is not document text (R18 allows it), but
 * it may contain personal data; BC-10 applies its retention to stored queries.
 *
 * @param keywords the free-text query as typed (≤ 200 chars), or {@code null}
 * @param locations governorate / locality filters
 * @param salaryMin salary filter lower bound, or {@code null}
 * @param salaryMax salary filter upper bound, or {@code null}
 * @param salaryCurrency ISO 4217 currency code of the salary filter, or {@code null} if there is no
 *     salary filter
 * @param contractTypes {@code ContractType} names
 * @param postedWithin {@code LAST_24_HOURS}, {@code LAST_7_DAYS}, {@code LAST_30_DAYS} or {@code
 *     null}
 * @param deadlineBefore deadline filter, or {@code null}
 * @param skills taxonomy skill codes
 * @param educationLevel education level code, or {@code null}
 * @param trainings training program codes (validated, not applied in Phase 1, G-XQ-28)
 * @param experienceMinYears experience filter lower bound in years, or {@code null}
 * @param experienceMaxYears experience filter upper bound in years, or {@code null}
 * @param sectors industry reference codes
 */
public record SearchCriteriaPayload(
    String keywords,
    List<CriteriaLocationPayload> locations,
    BigDecimal salaryMin,
    BigDecimal salaryMax,
    String salaryCurrency,
    Set<String> contractTypes,
    String postedWithin,
    LocalDate deadlineBefore,
    Set<String> skills,
    String educationLevel,
    Set<String> trainings,
    Integer experienceMinYears,
    Integer experienceMaxYears,
    Set<String> sectors) {

  /** Copies the collections; {@code null} becomes an empty collection. */
  public SearchCriteriaPayload {
    locations = locations == null ? List.of() : List.copyOf(locations);
    contractTypes = copy(contractTypes);
    skills = copy(skills);
    trainings = copy(trainings);
    sectors = copy(sectors);
  }

  private static <T> Set<T> copy(Set<T> values) {
    return values == null ? Set.of() : Set.copyOf(values);
  }
}
