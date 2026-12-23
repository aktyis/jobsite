package org.jobsite.jobdiscovery.api;

import java.time.LocalDate;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;
import org.jobsite.buildingblocks.domain.Result;
import org.jobsite.buildingblocks.sharedkernel.ContractType;
import org.jobsite.buildingblocks.sharedkernel.EducationLevel;
import org.jobsite.buildingblocks.sharedkernel.ExperienceRange;
import org.jobsite.buildingblocks.sharedkernel.Location;
import org.jobsite.buildingblocks.sharedkernel.SalaryRange;
import org.jobsite.buildingblocks.sharedkernel.SkillCode;
import org.jobsite.buildingblocks.sharedkernel.TrainingProgramCode;
import org.jobsite.jobdiscovery.api.dto.SearchCriteriaRequest;
import org.jobsite.jobdiscovery.api.dto.SearchCriteriaResponse;
import org.jobsite.jobdiscovery.domain.model.JobDiscoveryErrors;
import org.jobsite.jobdiscovery.domain.model.PostedWithin;
import org.jobsite.jobdiscovery.domain.model.SearchCriteria;

/**
 * Request criteria to {@link SearchCriteria} and back. Every malformed value is {@code
 * JOB_DISCOVERY_INVALID_CRITERIA} (400); taxonomy codes are checked later by the validator. A blank
 * text parameter counts as absent.
 */
final class CriteriaMapper {

  private CriteriaMapper() {}

  static Result<SearchCriteria> toCriteria(SearchCriteriaRequest r) {
    if (r == null) {
      return Result.success(
          new SearchCriteria(null, null, null, null, null, null, null, null, null, null, null));
    }
    try {
      Set<Location> locations =
          codes(r.governorates()).stream()
              .map(g -> new Location(g, null))
              .collect(Collectors.toSet());
      SalaryRange salary = null;
      if (r.salaryMin() != null || r.salaryMax() != null) {
        Result<SalaryRange> s = SalaryRange.of(r.salaryMin(), r.salaryMax(), null);
        if (!s.isSuccess()) {
          return invalid("The salary range is not valid.");
        }
        salary = s.value();
      }
      ExperienceRange experience = null;
      if (r.experienceMin() != null || r.experienceMax() != null) {
        Result<ExperienceRange> e = ExperienceRange.of(r.experienceMin(), r.experienceMax());
        if (!e.isSuccess()) {
          return invalid("The experience range is not valid.");
        }
        experience = e.value();
      }
      String education = text(r.educationLevel());
      return Result.success(
          new SearchCriteria(
              r.keywords(),
              locations,
              salary,
              codes(r.contractTypes()).stream()
                  .map(c -> ContractType.valueOf(c.toUpperCase(Locale.ROOT)))
                  .collect(Collectors.toSet()),
              text(r.postedWithin()) == null
                  ? null
                  : PostedWithin.valueOf(text(r.postedWithin()).toUpperCase(Locale.ROOT)),
              text(r.deadlineBefore()) == null ? null : LocalDate.parse(text(r.deadlineBefore())),
              codes(r.skills()).stream().map(SkillCode::new).collect(Collectors.toSet()),
              education == null ? null : new EducationLevel(education, 0),
              codes(r.trainings()).stream()
                  .map(TrainingProgramCode::new)
                  .collect(Collectors.toSet()),
              experience,
              Set.copyOf(codes(r.sectors()))));
    } catch (IllegalArgumentException | NullPointerException | java.time.DateTimeException e) {
      return invalid("A search criterion is not valid.");
    }
  }

  private static Result<SearchCriteria> invalid(String message) {
    return Result.failure(JobDiscoveryErrors.invalidCriteria(message));
  }

  private static String text(String s) {
    return s == null || s.isBlank() ? null : s.strip();
  }

  private static List<String> codes(List<String> values) {
    if (values == null) {
      return List.of();
    }
    return values.stream().filter(v -> v != null && !v.isBlank()).map(String::strip).toList();
  }

  static SearchCriteriaResponse toResponse(SearchCriteria c) {
    var salary = c.salaryRange();
    var experience = c.experienceRange();
    return new SearchCriteriaResponse(
        c.keywords(),
        sorted(c.locations().stream().map(Location::governorateCode).collect(Collectors.toSet())),
        sorted(c.sectors()),
        salary == null ? null : salary.min(),
        salary == null ? null : salary.max(),
        sorted(c.contractTypes().stream().map(ContractType::name).collect(Collectors.toSet())),
        c.postedWithin() == null ? null : c.postedWithin().name(),
        c.deadlineBefore(),
        sorted(c.skills().stream().map(SkillCode::value).collect(Collectors.toSet())),
        c.educationLevel() == null ? null : c.educationLevel().code(),
        sorted(c.trainings().stream().map(TrainingProgramCode::value).collect(Collectors.toSet())),
        experience == null ? null : experience.minYears(),
        experience == null ? null : experience.maxYears());
  }

  /** One entry per active criterion, named like the query parameters. */
  static Map<String, Object> activeFilters(SearchCriteria c) {
    Map<String, Object> m = new LinkedHashMap<>();
    var r = toResponse(c);
    put(m, "keywords", r.keywords());
    put(m, "governorates", r.governorates());
    put(m, "sectors", r.sectors());
    put(m, "salaryMin", r.salaryMin());
    put(m, "salaryMax", r.salaryMax());
    put(m, "contractTypes", r.contractTypes());
    put(m, "postedWithin", r.postedWithin());
    put(m, "deadlineBefore", r.deadlineBefore() == null ? null : r.deadlineBefore().toString());
    put(m, "skills", r.skills());
    put(m, "educationLevel", r.educationLevel());
    put(m, "trainings", r.trainings());
    put(m, "experienceMin", r.experienceMin());
    put(m, "experienceMax", r.experienceMax());
    return m;
  }

  private static void put(Map<String, Object> m, String key, Object value) {
    if (value == null || (value instanceof List<?> l && l.isEmpty())) {
      return;
    }
    m.put(key, value);
  }

  private static List<String> sorted(Set<String> values) {
    return values.stream().sorted(Comparator.naturalOrder()).toList();
  }
}
