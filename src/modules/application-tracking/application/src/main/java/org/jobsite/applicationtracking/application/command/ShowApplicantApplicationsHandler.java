package org.jobsite.applicationtracking.application.command;

import org.jobsite.buildingblocks.application.CommandHandler;
import org.jobsite.buildingblocks.domain.Result;

/** #48 (Q-SAGA-04): the same state-based row, hidden = false. */
public final class ShowApplicantApplicationsHandler
    implements CommandHandler<ShowApplicantApplications, Void> {

  private final VisibilityChange change;

  public ShowApplicantApplicationsHandler(CommandDependencies deps, PurgedSeekerGuard guard) {
    this.change = new VisibilityChange(deps, guard, false);
  }

  @Override
  public Class<ShowApplicantApplications> commandType() {
    return ShowApplicantApplications.class;
  }

  @Override
  public Result<Void> handle(ShowApplicantApplications command) {
    return change.apply(command.jobSeekerId(), command.eventAt(), "ShowApplicantApplications");
  }
}
