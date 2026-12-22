package org.jobsite.content.application.query;

import java.time.Clock;
import java.util.List;
import java.util.Objects;
import org.jobsite.buildingblocks.application.NonTransactionalQueryHandler;
import org.jobsite.buildingblocks.domain.Result;
import org.jobsite.buildingblocks.sharedkernel.JobPostingId;
import org.jobsite.content.domain.policy.FeaturedJobsPolicy;
import org.jobsite.content.domain.port.ContentReader;

/** GetFeaturedJobPostingIds: cached picks through FeaturedJobsPolicy at now (INV-12). */
public final class GetFeaturedJobPostingIdsHandler
    implements NonTransactionalQueryHandler<GetFeaturedJobPostingIds, List<JobPostingId>> {

  private final ContentReader reader;
  private final Clock clock;
  private final int max;

  public GetFeaturedJobPostingIdsHandler(ContentReader reader, Clock clock, int max) {
    this.reader = Objects.requireNonNull(reader, "reader");
    this.clock = Objects.requireNonNull(clock, "clock");
    this.max = max;
  }

  @Override
  public Class<GetFeaturedJobPostingIds> queryType() {
    return GetFeaturedJobPostingIds.class;
  }

  @Override
  public Result<List<JobPostingId>> handle(GetFeaturedJobPostingIds q) {
    return Reads.guarded(() ->
        Result.success(FeaturedJobsPolicy.select(reader.featuredJobPicks(), clock.instant(), max)));
  }
}
