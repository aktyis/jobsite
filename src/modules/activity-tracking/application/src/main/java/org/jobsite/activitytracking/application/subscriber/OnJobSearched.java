package org.jobsite.activitytracking.application.subscriber;

import java.util.HashSet;
import java.util.Set;
import org.jobsite.activitytracking.application.command.TrackActivityService;
import org.jobsite.activitytracking.domain.model.SearchFilter;
import org.jobsite.activitytracking.domain.model.SourceActivity;
import org.jobsite.jobdiscovery.contracts.events.CriteriaLocationPayload;
import org.jobsite.jobdiscovery.contracts.events.JobSearched;
import org.jobsite.jobdiscovery.contracts.events.SearchCriteriaPayload;

/**
 * Records {@code JobSearched}. Only keywords and code-valued filters are taken from the criteria
 * (Q-BC10-P11): salary, dates, trainings and experience stay behind.
 */
public final class OnJobSearched extends TrackingSubscriber<JobSearched> {

  public OnJobSearched(TrackActivityService service) {
    super(JobSearched.class, "OnJobSearched", service);
  }

  @Override
  protected SourceActivity translate(JobSearched e) {
    return new SourceActivity.JobSearched(
        e.searcherId(),
        e.guestSessionId() == null ? null : e.guestSessionId().toString(),
        filter(e.criteria()),
        e.resultCount());
  }

  private static SearchFilter filter(SearchCriteriaPayload c) {
    Set<String> governorates = new HashSet<>();
    Set<String> localities = new HashSet<>();
    for (CriteriaLocationPayload location : c.locations()) {
      if (location == null) {
        continue;
      }
      if (location.governorate() != null) {
        governorates.add(location.governorate());
      }
      if (location.locality() != null) {
        localities.add(location.locality());
      }
    }
    return new SearchFilter(
        c.keywords(),
        c.contractTypes(),
        c.skills(),
        c.sectors(),
        c.educationLevel(),
        c.postedWithin(),
        governorates,
        localities);
  }
}
