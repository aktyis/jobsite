package org.jobsite.notification.infrastructure.adapter;

import java.util.Objects;
import java.util.Optional;
import org.jobsite.buildingblocks.domain.Result;
import org.jobsite.buildingblocks.sharedkernel.JobPostingId;
import org.jobsite.buildingblocks.sharedkernel.Language;
import org.jobsite.jobposting.contracts.api.JobPostingReader;
import org.jobsite.jobposting.contracts.api.JobPostingView;
import org.jobsite.notification.domain.model.JobInfo;
import org.jobsite.notification.domain.model.NotificationErrors;
import org.jobsite.notification.domain.port.JobInfoPort;
import org.springframework.beans.factory.ObjectProvider;

/** BC-07 {@code JobPostingReader} as the {@link JobInfoPort}; an unparsable language is AR. */
public final class JobInfoAdapter implements JobInfoPort {

  private static final System.Logger LOG = System.getLogger(JobInfoAdapter.class.getName());

  private final ObjectProvider<JobPostingReader> upstream;

  public JobInfoAdapter(ObjectProvider<JobPostingReader> upstream) {
    this.upstream = Objects.requireNonNull(upstream, "upstream");
  }

  @Override
  public Result<Optional<JobInfo>> find(JobPostingId id) {
    try {
      return Result.success(upstream.getObject().findById(id).map(JobInfoAdapter::map));
    } catch (RuntimeException e) {
      LOG.log(
          System.Logger.Level.WARNING,
          "job lookup failed: jobPostingId="
              + id.value()
              + " error="
              + e.getClass().getSimpleName());
      return Result.failure(NotificationErrors.lookupUnavailable());
    }
  }

  private static JobInfo map(JobPostingView v) {
    Language language =
        v.titleLanguage() == null
            ? Language.AR
            : Language.of(v.titleLanguage()).isSuccess()
                ? Language.of(v.titleLanguage()).value()
                : Language.AR;
    return new JobInfo(v.jobPostingId(), v.employerId(), v.title(), language);
  }
}
