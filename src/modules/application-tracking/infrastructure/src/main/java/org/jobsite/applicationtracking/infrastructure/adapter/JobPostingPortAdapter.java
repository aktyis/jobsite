package org.jobsite.applicationtracking.infrastructure.adapter;

import java.util.Objects;
import java.util.Optional;
import org.jobsite.applicationtracking.domain.model.ApplicationTrackingErrors;
import org.jobsite.applicationtracking.domain.model.JobSnapshot;
import org.jobsite.applicationtracking.domain.model.PostingSource;
import org.jobsite.applicationtracking.domain.port.JobPostingPort;
import org.jobsite.buildingblocks.domain.Result;
import org.jobsite.buildingblocks.sharedkernel.JobPostingId;
import org.jobsite.buildingblocks.sharedkernel.Language;
import org.jobsite.jobposting.contracts.api.JobPostingReader;
import org.jobsite.jobposting.contracts.api.JobPostingView;
import org.springframework.beans.factory.ObjectProvider;

/**
 * BC-07 {@code JobPostingReader} as the {@link JobPostingPort}. The provider returns strings: an
 * unknown status or source type makes the job "not open" (code-only ERROR log); an unparsable title
 * language is a contract bug and counts as an outage (nothing is stored). Any exception of the
 * provider is {@code _UPSTREAM_UNAVAILABLE}. The upstream bean is resolved at call time.
 */
public final class JobPostingPortAdapter implements JobPostingPort {

  private static final System.Logger LOG = System.getLogger(JobPostingPortAdapter.class.getName());

  /** Status given to a job whose source type is unknown: never ACTIVE, so never open. */
  static final String UNSUPPORTED_SOURCE = "UNSUPPORTED_SOURCE";

  private final ObjectProvider<JobPostingReader> upstream;

  public JobPostingPortAdapter(ObjectProvider<JobPostingReader> upstream) {
    this.upstream = Objects.requireNonNull(upstream, "upstream");
  }

  @Override
  public Result<JobSnapshot> findJob(JobPostingId id) {
    Optional<JobPostingView> found;
    try {
      found = upstream.getObject().findById(id);
    } catch (RuntimeException e) {
      LOG.log(
          System.Logger.Level.WARNING,
          "job posting module failed: jobPostingId="
              + id.value()
              + " error="
              + e.getClass().getSimpleName());
      return Result.failure(ApplicationTrackingErrors.upstreamUnavailable());
    }
    if (found.isEmpty()) {
      return Result.failure(ApplicationTrackingErrors.jobNotFound());
    }
    return map(found.get());
  }

  static Result<JobSnapshot> map(JobPostingView v) {
    Result<Language> language = Language.of(v.titleLanguage());
    if (language.isFailure()) {
      LOG.log(
          System.Logger.Level.ERROR,
          "job posting has an unsupported title language: jobPostingId="
              + v.jobPostingId().value());
      return Result.failure(ApplicationTrackingErrors.upstreamUnavailable());
    }
    PostingSource source = source(v.sourceType());
    String status = v.status();
    if (source == null) {
      LOG.log(
          System.Logger.Level.ERROR,
          "job posting has an unknown source type: jobPostingId=" + v.jobPostingId().value());
      source = PostingSource.EMPLOYER;
      status = UNSUPPORTED_SOURCE;
    }
    return Result.success(
        new JobSnapshot(
            v.jobPostingId(),
            status == null ? UNSUPPORTED_SOURCE : status,
            source,
            v.employerId(),
            v.backlinkUrl(),
            v.title(),
            language.value()));
  }

  private static PostingSource source(String sourceType) {
    if (sourceType == null) {
      return null;
    }
    return switch (sourceType) {
      case "EMPLOYER" -> PostingSource.EMPLOYER;
      case "PARTNER" -> PostingSource.PARTNER;
      default -> null;
    };
  }
}
