package org.jobsite.jobdiscovery.infrastructure.adapter;

import java.util.List;
import java.util.Objects;
import java.util.Optional;
import org.jobsite.buildingblocks.sharedkernel.JobPostingId;
import org.jobsite.jobdiscovery.domain.model.JobPostingSnapshot;
import org.jobsite.jobdiscovery.domain.port.JobPostingReaderPort;
import org.jobsite.jobposting.contracts.api.JobPostingReader;
import org.jobsite.jobposting.contracts.api.JobPostingView;
import org.jobsite.jobposting.contracts.api.RequiredSkillView;
import org.springframework.beans.factory.ObjectProvider;

/** BC-07 {@link JobPostingReader} as the listing source. The upstream bean is resolved per call. */
public final class JobPostingReaderAdapter implements JobPostingReaderPort {

  private final ObjectProvider<JobPostingReader> upstream;

  public JobPostingReaderAdapter(ObjectProvider<JobPostingReader> upstream) {
    this.upstream = Objects.requireNonNull(upstream, "upstream");
  }

  @Override
  public Optional<JobPostingSnapshot> findById(JobPostingId id) {
    return upstream.getObject().findById(id).map(JobPostingReaderAdapter::snapshot);
  }

  @Override
  public Optional<String> findSchemaOrgJsonLd(JobPostingId id) {
    return upstream.getObject().findSchemaOrgJsonLd(id);
  }

  static JobPostingSnapshot snapshot(JobPostingView v) {
    List<String> skills =
        v.requiredSkills() == null
            ? List.of()
            : v.requiredSkills().stream().map(RequiredSkillView::skillCode).toList();
    return new JobPostingSnapshot(
        v.jobPostingId(),
        v.status(),
        v.visibility(),
        v.sourceType(),
        v.employerId(),
        v.sourceName(),
        v.backlinkUrl(),
        v.title(),
        v.titleLanguage(),
        v.summary(),
        v.occupationCode(),
        skills,
        v.contractType(),
        v.educationLevel(),
        v.experienceMin(),
        v.experienceMax(),
        v.workArrangement(),
        v.governorate(),
        v.locality(),
        v.salaryMin(),
        v.salaryMax(),
        v.salaryCurrency(),
        v.deadline(),
        v.publishedAt());
  }
}
