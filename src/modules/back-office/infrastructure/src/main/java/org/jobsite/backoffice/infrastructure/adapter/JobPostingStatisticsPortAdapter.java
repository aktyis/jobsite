package org.jobsite.backoffice.infrastructure.adapter;

import java.time.Instant;
import java.util.List;
import java.util.Objects;
import org.jobsite.backoffice.domain.model.GroupCount;
import org.jobsite.backoffice.domain.model.PostingGrouping;
import org.jobsite.backoffice.domain.port.JobPostingStatisticsPort;
import org.jobsite.buildingblocks.domain.Result;
import org.jobsite.jobposting.contracts.api.JobPostingAdminReader;
import org.springframework.beans.factory.ObjectProvider;

/** BC-07 posting counts for reports (package 9.2). */
public final class JobPostingStatisticsPortAdapter implements JobPostingStatisticsPort {

  private final ObjectProvider<JobPostingAdminReader> admin;

  public JobPostingStatisticsPortAdapter(ObjectProvider<JobPostingAdminReader> admin) {
    this.admin = Objects.requireNonNull(admin, "admin");
  }

  @Override
  public Result<List<GroupCount>> countPublished(PostingGrouping by, Instant from, Instant to) {
    return Upstream.call(
        "job-posting",
        () ->
            Upstream.get(admin)
                .countPublished(by.name(), from, to)
                .map(counts ->
                    counts.stream().map(g -> new GroupCount(g.groupKey(), g.count())).toList()));
  }
}
