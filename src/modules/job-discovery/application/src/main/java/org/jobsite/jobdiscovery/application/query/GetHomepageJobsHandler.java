package org.jobsite.jobdiscovery.application.query;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import org.jobsite.buildingblocks.application.QueryHandler;
import org.jobsite.buildingblocks.domain.Result;
import org.jobsite.buildingblocks.sharedkernel.JobPostingId;
import org.jobsite.jobdiscovery.domain.model.HomepageJobs;
import org.jobsite.jobdiscovery.domain.model.IndexHit;
import org.jobsite.jobdiscovery.domain.model.IndexQuerySpec;
import org.jobsite.jobdiscovery.domain.model.IndexSearchResult;
import org.jobsite.jobdiscovery.domain.model.IndexSearchSpec;
import org.jobsite.jobdiscovery.domain.model.IndexSort;
import org.jobsite.jobdiscovery.domain.model.JobDiscoveryErrors;
import org.jobsite.jobdiscovery.domain.model.JobListingCard;
import org.jobsite.jobdiscovery.domain.model.JobListingDocument;
import org.jobsite.jobdiscovery.domain.model.TermsFilter;
import org.jobsite.jobdiscovery.domain.port.FeaturedJobsPort;
import org.jobsite.jobdiscovery.domain.port.JobListingIndex;

/** The newest searchable jobs and the featured ones (editor order, only searchable ones). */
public final class GetHomepageJobsHandler implements QueryHandler<GetHomepageJobs, HomepageJobs> {

  private static final System.Logger LOG = System.getLogger(GetHomepageJobsHandler.class.getName());

  private final JobListingIndex listings;
  private final FeaturedJobsPort featured;
  private final int maxSize;

  public GetHomepageJobsHandler(JobListingIndex listings, FeaturedJobsPort featured, int maxSize) {
    this.listings = Objects.requireNonNull(listings, "listings");
    this.featured = Objects.requireNonNull(featured, "featured");
    this.maxSize = maxSize;
  }

  @Override
  public Class<GetHomepageJobs> queryType() {
    return GetHomepageJobs.class;
  }

  @Override
  public Result<HomepageJobs> handle(GetHomepageJobs q) {
    int limit = Math.max(1, Math.min(q.latestLimit(), maxSize));
    IndexSearchSpec spec =
        new IndexSearchSpec(
            new IndexQuerySpec(List.of(new TermsFilter("searchable", List.of("true"))), List.of()),
            new IndexSort("publishedAt", false),
            0,
            limit);
    Result<IndexSearchResult> latest = listings.search(spec);
    if (!latest.isSuccess()) {
      return Result.failure(JobDiscoveryErrors.searchUnavailable());
    }
    List<JobListingCard> latestCards = new ArrayList<>();
    for (IndexHit h : latest.value().hits()) {
      latestCards.add(h.document().toCard());
    }
    return Result.success(new HomepageJobs(latestCards, featuredCards()));
  }

  private List<JobListingCard> featuredCards() {
    try {
      List<JobPostingId> ids = featured.featuredJobPostingIds();
      if (ids.isEmpty()) {
        return List.of();
      }
      Map<JobPostingId, JobListingDocument> byId = new HashMap<>();
      for (JobListingDocument d : listings.findByIds(ids)) {
        byId.put(d.jobPostingId(), d);
      }
      List<JobListingCard> out = new ArrayList<>();
      for (JobPostingId id : ids) {
        JobListingDocument d = byId.get(id);
        if (d != null && d.searchable()) {
          out.add(d.toCard());
        }
      }
      return out;
    } catch (RuntimeException e) {
      LOG.log(
          System.Logger.Level.WARNING,
          "featured jobs unavailable: " + e.getClass().getSimpleName());
      return List.of();
    }
  }
}
