package org.jobsite.jobdiscovery.application.command;

import org.jobsite.buildingblocks.application.CommandHandler;
import org.jobsite.buildingblocks.domain.Result;

/** #48: a reactivated seeker gets alerts for jobs published from now on (no back-fill). */
public final class ResumeAlertsForSeekerHandler
    implements CommandHandler<ResumeAlertsForSeeker, Integer> {

  private final AlertStateUpdater shared;

  public ResumeAlertsForSeekerHandler(AlertStateUpdater shared) {
    this.shared = shared;
  }

  @Override
  public Class<ResumeAlertsForSeeker> commandType() {
    return ResumeAlertsForSeeker.class;
  }

  @Override
  public Result<Integer> handle(ResumeAlertsForSeeker c) {
    return shared.apply(c.seeker(), false, c.eventAt());
  }
}
