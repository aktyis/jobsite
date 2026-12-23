package org.jobsite.jobdiscovery.application.query;

import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import org.jobsite.buildingblocks.application.QueryHandler;
import org.jobsite.buildingblocks.domain.Result;
import org.jobsite.buildingblocks.sharedkernel.JobPostingId;
import org.jobsite.jobdiscovery.domain.model.InterestedJobView;
import org.jobsite.jobdiscovery.domain.model.InterestedList;
import org.jobsite.jobdiscovery.domain.model.JobDiscoveryErrors;
import org.jobsite.jobdiscovery.domain.model.JobListingDocument;
import org.jobsite.jobdiscovery.domain.model.SavedJob;
import org.jobsite.jobdiscovery.domain.port.JobListingIndex;
import org.jobsite.jobdiscovery.domain.repository.InterestedListRepository;

/**
 * US-07: the saved jobs, newest first. A job that is no longer open stays in the list, marked
 * unavailable (INV-BC12-05).
 */
public final class GetInterestedListHandler
    implements QueryHandler<GetInterestedList, List<InterestedJobView>> {

  private static final String EXPIRED = "EXPIRED";

  private final InterestedListRepository lists;
  private final JobListingIndex listings;

  public GetInterestedListHandler(InterestedListRepository lists, JobListingIndex listings) {
    this.lists = Objects.requireNonNull(lists, "lists");
    this.listings = Objects.requireNonNull(listings, "listings");
  }

  @Override
  public Class<GetInterestedList> queryType() {
    return GetInterestedList.class;
  }

  @Override
  public Result<List<InterestedJobView>> handle(GetInterestedList q) {
    InterestedList list = lists.findById(q.seeker()).orElse(null);
    if (list == null || list.savedJobs().isEmpty()) {
      return Result.success(List.of());
    }
    Map<JobPostingId, JobListingDocument> byId = new HashMap<>();
    try {
      for (JobListingDocument d :
          listings.findByIds(list.savedJobs().stream().map(SavedJob::jobPostingId).toList())) {
        byId.put(d.jobPostingId(), d);
      }
    } catch (RuntimeException e) {
      return Result.failure(JobDiscoveryErrors.searchUnavailable());
    }
    return Result.success(
        list.savedJobs().stream()
            .sorted(Comparator.comparing(SavedJob::savedAt).reversed())
            .map(s -> view(s, byId.get(s.jobPostingId())))
            .toList());
  }

  private static InterestedJobView view(SavedJob saved, JobListingDocument d) {
    if (d == null) {
      return new InterestedJobView(
          saved.jobPostingId().value(), "", "", "UNKNOWN", false, false, null, saved.savedAt());
    }
    return new InterestedJobView(
        d.jobPostingId().value(),
        d.title(),
        d.companyName(),
        d.status(),
        d.searchable(),
        EXPIRED.equals(d.status()),
        d.deadline(),
        saved.savedAt());
  }
}
