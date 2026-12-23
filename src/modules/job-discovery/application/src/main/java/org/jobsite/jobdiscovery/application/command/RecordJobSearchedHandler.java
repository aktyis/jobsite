package org.jobsite.jobdiscovery.application.command;

import java.util.Objects;
import org.jobsite.buildingblocks.application.CommandHandler;
import org.jobsite.buildingblocks.application.EventPublisher;
import org.jobsite.buildingblocks.domain.Result;
import org.jobsite.jobdiscovery.contracts.events.JobSearched;
import org.jobsite.jobdiscovery.domain.model.GuestViewer;
import org.jobsite.jobdiscovery.domain.model.SeekerViewer;

/** #29: one {@code JobSearched} per search. The API layer sends it after the response. */
public final class RecordJobSearchedHandler implements CommandHandler<RecordJobSearched, Void> {

  private final EventPublisher publisher;

  public RecordJobSearchedHandler(EventPublisher publisher) {
    this.publisher = Objects.requireNonNull(publisher, "publisher");
  }

  @Override
  public Class<RecordJobSearched> commandType() {
    return RecordJobSearched.class;
  }

  @Override
  public Result<Void> handle(RecordJobSearched c) {
    var searcher = c.viewer() instanceof SeekerViewer s ? s.id() : null;
    var session = c.viewer() instanceof GuestViewer g ? g.guestSessionId() : null;
    publisher.publish(
        new JobSearched(searcher, session, CriteriaPayloads.of(c.criteria()), c.resultCount()));
    return Result.success();
  }
}
