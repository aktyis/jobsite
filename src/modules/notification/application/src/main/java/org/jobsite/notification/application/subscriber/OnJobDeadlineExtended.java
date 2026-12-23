package org.jobsite.notification.application.subscriber;

import org.jobsite.buildingblocks.application.IntegrationEventHandler;
import org.jobsite.buildingblocks.contracts.EventEnvelope;
import org.jobsite.buildingblocks.domain.Result;
import org.jobsite.jobposting.contracts.events.JobDeadlineExtended;

/** #24 JobDeadlineExtended: acknowledged, nobody is notified in Phase 1 (G-XQ-09). */
public final class OnJobDeadlineExtended implements IntegrationEventHandler<JobDeadlineExtended> {

  public static final String NAME = Subscribers.PREFIX + "OnJobDeadlineExtended";

  @Override
  public Class<JobDeadlineExtended> eventType() {
    return JobDeadlineExtended.class;
  }

  @Override
  public String name() {
    return NAME;
  }

  @Override
  public Result<Void> handle(EventEnvelope<JobDeadlineExtended> envelope) {
    return Result.success();
  }
}
