package org.jobsite.applicationtracking.application.command;

import org.jobsite.buildingblocks.application.CommandHandler;
import org.jobsite.buildingblocks.domain.Result;

/** #9 (Q-SAGA-04): one visibility row, no application row is touched. */
public final class HideApplicantApplicationsHandler
    implements CommandHandler<HideApplicantApplications, Void> {

  private final VisibilityChange change;

  public HideApplicantApplicationsHandler(CommandDependencies deps, PurgedSeekerGuard guard) {
    this.change = new VisibilityChange(deps, guard, true);
  }

  @Override
  public Class<HideApplicantApplications> commandType() {
    return HideApplicantApplications.class;
  }

  @Override
  public Result<Void> handle(HideApplicantApplications command) {
    return change.apply(command.jobSeekerId(), command.eventAt(), "HideApplicantApplications");
  }
}
