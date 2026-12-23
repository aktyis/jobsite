package org.jobsite.jobdiscovery.application.command;

import org.jobsite.buildingblocks.application.CommandHandler;
import org.jobsite.buildingblocks.domain.Result;

/** #9: a deactivated seeker gets no alerts (INV-BC12-14). */
public final class SuspendAlertsForSeekerHandler
    implements CommandHandler<SuspendAlertsForSeeker, Integer> {

  private final AlertStateUpdater shared;

  public SuspendAlertsForSeekerHandler(AlertStateUpdater shared) {
    this.shared = shared;
  }

  @Override
  public Class<SuspendAlertsForSeeker> commandType() {
    return SuspendAlertsForSeeker.class;
  }

  @Override
  public Result<Integer> handle(SuspendAlertsForSeeker c) {
    return shared.apply(c.seeker(), true, c.eventAt());
  }
}
