package org.jobsite.cvjobanalysis.infrastructure.adapter;

import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.Optional;
import org.jobsite.buildingblocks.domain.Result;
import org.jobsite.buildingblocks.sharedkernel.ExperienceRange;
import org.jobsite.buildingblocks.sharedkernel.JobPostingId;
import org.jobsite.buildingblocks.sharedkernel.Language;
import org.jobsite.buildingblocks.sharedkernel.Location;
import org.jobsite.buildingblocks.sharedkernel.OccupationCode;
import org.jobsite.buildingblocks.sharedkernel.SalaryRange;
import org.jobsite.buildingblocks.sharedkernel.SkillCode;
import org.jobsite.buildingblocks.sharedkernel.WorkArrangement;
import org.jobsite.cvjobanalysis.domain.model.CvJobAnalysisErrors;
import org.jobsite.cvjobanalysis.domain.model.LanguageProficiency;
import org.jobsite.cvjobanalysis.domain.model.SkillImportance;
import org.jobsite.cvjobanalysis.domain.port.JobPostingReader;
import org.jobsite.cvjobanalysis.domain.port.PostingData;
import org.jobsite.cvjobanalysis.domain.port.PostingSource;
import org.jobsite.cvjobanalysis.domain.port.StructuredSkill;
import org.jobsite.jobposting.contracts.api.JobPostingView;
import org.springframework.beans.factory.ObjectProvider;

/** BC-07 as the {@link JobPostingReader} port (resolved at call time). */
public final class JobPostingReaderAdapter implements JobPostingReader {

  private static final System.Logger LOG =
      System.getLogger(JobPostingReaderAdapter.class.getName());

  private final ObjectProvider<org.jobsite.jobposting.contracts.api.JobPostingReader> upstream;

  public JobPostingReaderAdapter(
      ObjectProvider<org.jobsite.jobposting.contracts.api.JobPostingReader> upstream) {
    this.upstream = Objects.requireNonNull(upstream, "upstream");
  }

  @Override
  public Result<Optional<PostingData>> findById(JobPostingId id) {
    Optional<JobPostingView> read;
    try {
      read = upstream.getObject().findById(id);
    } catch (RuntimeException e) {
      LOG.log(System.Logger.Level.WARNING, "BC-07 posting read failed: " + e.getClass().getName());
      return Result.failure(CvJobAnalysisErrors.upstreamUnavailable());
    }
    // a mapping error is a data bug, not an outage: it propagates instead of being retried as one
    return Result.success(read.map(JobPostingReaderAdapter::map));
  }

  private static PostingData map(JobPostingView v) {
    List<StructuredSkill> skills = new ArrayList<>();
    v.requiredSkills()
        .forEach(s ->
            skills.add(
                new StructuredSkill(
                    new SkillCode(s.skillCode()),
                    "PREFERRED".equals(s.importance())
                        ? SkillImportance.PREFERRED
                        : SkillImportance.REQUIRED)));
    List<LanguageProficiency> languages = new ArrayList<>();
    v.languageRequirements()
        .forEach(l -> {
          Language language = language(l.language());
          if (language != null && l.levelCode() != null && !l.levelCode().isBlank()) {
            languages.add(new LanguageProficiency(language, l.levelCode()));
          }
        });
    return new PostingData(
        v.jobPostingId(),
        v.employerId(),
        "PARTNER".equals(v.sourceType()) ? PostingSource.PARTNER : PostingSource.EMPLOYER,
        v.title(),
        orEnglish(language(v.titleLanguage())),
        v.summary(),
        orEnglish(language(v.summaryLanguage())),
        v.occupationCode() == null ? null : new OccupationCode(v.occupationCode()),
        skills,
        v.educationLevel(),
        v.experienceMin() == null && v.experienceMax() == null
            ? null
            : new ExperienceRange(v.experienceMin(), v.experienceMax()),
        WorkArrangement.valueOf(v.workArrangement()),
        v.governorate() == null || v.governorate().isBlank()
            ? null
            : new Location(v.governorate(), v.locality()),
        v.salaryMin() == null && v.salaryMax() == null
            ? null
            : new SalaryRange(
                v.salaryMin(),
                v.salaryMax(),
                v.salaryCurrency() == null
                    ? null
                    : java.util.Currency.getInstance(v.salaryCurrency())),
        languages,
        v.genderRequirement());
  }

  private static Language language(String s) {
    if (s == null) {
      return null;
    }
    try {
      return Language.valueOf(s.strip().toUpperCase(java.util.Locale.ROOT));
    } catch (IllegalArgumentException e) {
      return null;
    }
  }

  private static Language orEnglish(Language l) {
    return l == null ? Language.EN : l;
  }
}
