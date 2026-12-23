package org.jobsite.activitytracking.application.subscriber;

import org.jobsite.activitytracking.application.command.TrackActivityService;
import org.jobsite.activitytracking.domain.model.SourceActivity;
import org.jobsite.jobdiscovery.contracts.events.SearchSaved;

/** Records {@code SearchSaved} as an activity (package §5.4). */
public final class OnSearchSaved extends TrackingSubscriber<SearchSaved> {

  public OnSearchSaved(TrackActivityService service) {
    super(SearchSaved.class, "OnSearchSaved", service);
  }

  @Override
  protected SourceActivity translate(SearchSaved e) {
    return new SourceActivity.SearchSaved(e.jobSeekerId(), e.savedSearchId());
  }
}
