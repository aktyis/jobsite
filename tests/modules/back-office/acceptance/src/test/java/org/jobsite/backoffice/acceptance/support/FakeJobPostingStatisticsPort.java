package org.jobsite.backoffice.acceptance.support;

import java.time.Instant;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import org.jobsite.backoffice.domain.model.GroupCount;
import org.jobsite.backoffice.domain.model.PostingGrouping;
import org.jobsite.backoffice.domain.port.JobPostingStatisticsPort;
import org.jobsite.buildingblocks.domain.Result;

/** BC-07 {@code countPublished} as seen by BC-14. */
public final class FakeJobPostingStatisticsPort extends FakePort
    implements JobPostingStatisticsPort {

  private final Map<PostingGrouping, List<GroupCount>> groups =
      new EnumMap<>(PostingGrouping.class);

  FakeJobPostingStatisticsPort(CallLog log) {
    super("postingStatistics", log);
  }

  public void groups(PostingGrouping grouping, GroupCount... counts) {
    groups.put(grouping, List.of(counts));
  }

  @Override
  public Result<List<GroupCount>> countPublished(PostingGrouping by, Instant from, Instant to) {
    return call("countPublished", by, () -> groups.getOrDefault(by, List.of()), by, from, to);
  }
}
