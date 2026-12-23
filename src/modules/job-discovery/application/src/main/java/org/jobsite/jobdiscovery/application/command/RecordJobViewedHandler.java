package org.jobsite.jobdiscovery.application.command;

import java.util.Objects;
import org.jobsite.buildingblocks.application.CommandHandler;
import org.jobsite.buildingblocks.application.EventPublisher;
import org.jobsite.buildingblocks.domain.Result;
import org.jobsite.jobdiscovery.contracts.events.JobViewed;
import org.jobsite.jobdiscovery.domain.model.GuestViewer;
import org.jobsite.jobdiscovery.domain.model.SeekerViewer;

/** #30: one {@code JobViewed} per opened job detail. */
public final class RecordJobViewedHandler implements CommandHandler<RecordJobViewed, Void> {

  private final EventPublisher publisher;

  public RecordJobViewedHandler(EventPublisher publisher) {
    this.publisher = Objects.requireNonNull(publisher, "publisher");
  }

  @Override
  public Class<RecordJobViewed> commandType() {
    return RecordJobViewed.class;
  }

  @Override
  public Result<Void> handle(RecordJobViewed c) {
    var viewer = c.viewer() instanceof SeekerViewer s ? s.id() : null;
    var session = c.viewer() instanceof GuestViewer g ? g.guestSessionId() : null;
    publisher.publish(new JobViewed(viewer, session, c.job()));
    return Result.success();
  }
}
