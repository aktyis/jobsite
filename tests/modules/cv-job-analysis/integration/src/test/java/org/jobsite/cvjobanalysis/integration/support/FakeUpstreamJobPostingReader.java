package org.jobsite.cvjobanalysis.integration.support;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.ConcurrentHashMap;
import org.jobsite.buildingblocks.sharedkernel.EmployerId;
import org.jobsite.buildingblocks.sharedkernel.JobPostingId;
import org.jobsite.jobposting.contracts.api.JobPostingReader;
import org.jobsite.jobposting.contracts.api.JobPostingView;
import org.jobsite.jobposting.contracts.api.LanguageRequirementView;
import org.jobsite.jobposting.contracts.api.RequiredSkillView;

/** Fake of the BC-07 {@link JobPostingReader} contract. */
public final class FakeUpstreamJobPostingReader implements JobPostingReader {

  private final Map<JobPostingId, JobPostingView> views = new ConcurrentHashMap<>();

  public void put(JobPostingView view) {
    views.put(view.jobPostingId(), view);
  }

  /** An ACTIVE posting as BC-07 shows it, with the analysis-relevant fields given. */
  public static JobPostingView view(
      JobPostingId id,
      EmployerId employer,
      String title,
      String summary,
      String occupationCode,
      List<RequiredSkillView> skills,
      Integer experienceMin,
      Integer experienceMax,
      String governorate) {
    return new JobPostingView(
        id,
        "ACTIVE",
        employer == null ? "PARTNER" : "EMPLOYER",
        employer,
        null,
        null,
        null,
        null,
        title,
        "EN",
        summary,
        "EN",
        occupationCode,
        skills,
        "FULL_TIME",
        null,
        experienceMin,
        experienceMax,
        "PHYSICAL",
        governorate,
        null,
        "ANY",
        1,
        List.<LanguageRequirementView>of(),
        (BigDecimal) null,
        (BigDecimal) null,
        null,
        LocalDate.of(2027, 1, 31),
        false,
        "PUBLIC",
        null,
        null,
        Instant.parse("2026-12-22T09:00:00Z"),
        true);
  }

  @Override
  public Optional<JobPostingView> findById(JobPostingId id) {
    return Optional.ofNullable(views.get(id));
  }

  @Override
  public Optional<String> findSchemaOrgJsonLd(JobPostingId id) {
    return Optional.empty();
  }
}
