package org.jobsite.jobdiscovery.application.query;

import java.util.List;
import java.util.Map;
import java.util.Objects;
import org.jobsite.buildingblocks.application.NonTransactionalQueryHandler;
import org.jobsite.buildingblocks.domain.Result;
import org.jobsite.buildingblocks.sharedkernel.JobPostingId;
import org.jobsite.jobdiscovery.domain.model.JobDetail;
import org.jobsite.jobdiscovery.domain.model.JobDiscoveryErrors;
import org.jobsite.jobdiscovery.domain.model.JobListingDocument;
import org.jobsite.jobdiscovery.domain.model.SeekerViewer;
import org.jobsite.jobdiscovery.domain.port.JobListingIndex;
import org.jobsite.jobdiscovery.domain.port.MatchingQueryPort;
import org.jobsite.jobdiscovery.domain.service.SeoDataFactory;

/**
 * US-01: the detail of one open job, read only from the index (BC-07 is not called). A seeker also
 * gets the match percentage (null when BC-11 cannot answer).
 */
public final class GetJobDetailHandler
    implements NonTransactionalQueryHandler<GetJobDetail, JobDetail> {

  private final JobListingIndex listings;
  private final MatchLookup matching;
  private final SeoDataFactory seo;

  public GetJobDetailHandler(
      JobListingIndex listings, MatchingQueryPort matching, SeoDataFactory seo) {
    this.listings = Objects.requireNonNull(listings, "listings");
    this.matching = new MatchLookup(matching);
    this.seo = Objects.requireNonNull(seo, "seo");
  }

  @Override
  public Class<GetJobDetail> queryType() {
    return GetJobDetail.class;
  }

  @Override
  public Result<JobDetail> handle(GetJobDetail q) {
    JobListingDocument d;
    try {
      d = listings.findById(q.id()).filter(JobListingDocument::searchable).orElse(null);
    } catch (RuntimeException e) {
      return Result.failure(JobDiscoveryErrors.searchUnavailable());
    }
    if (d == null) {
      return Result.failure(JobDiscoveryErrors.jobNotFound());
    }
    Integer percentage = null;
    if (q.viewer() instanceof SeekerViewer s) {
      Map<JobPostingId, Integer> looked = matching.percentages(s.id(), List.of(q.id()));
      percentage = looked == null ? null : looked.get(q.id());
    }
    return Result.success(
        new JobDetail(
            d.toCard().withMatchPercentage(percentage),
            d.summary(),
            d.skillCodes(),
            d.educationLevel(),
            d.experienceMin(),
            d.experienceMax(),
            d.occupationCode(),
            d.sectorCode(),
            seo.of(d),
            d.schemaOrgJsonLd(),
            percentage));
  }
}
