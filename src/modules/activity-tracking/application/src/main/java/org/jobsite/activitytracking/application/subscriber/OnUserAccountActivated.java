package org.jobsite.activitytracking.application.subscriber;

import org.jobsite.activitytracking.application.command.TrackActivityService;
import org.jobsite.activitytracking.domain.model.AccountKind;
import org.jobsite.activitytracking.domain.model.SourceActivity;
import org.jobsite.identityaccess.contracts.events.UserAccountActivated;

/** Records {@code UserAccountActivated} as an activity (package §5.4). */
public final class OnUserAccountActivated extends TrackingSubscriber<UserAccountActivated> {

  public OnUserAccountActivated(TrackActivityService service) {
    super(UserAccountActivated.class, "OnUserAccountActivated", service);
  }

  @Override
  protected SourceActivity translate(UserAccountActivated e) {
    return new SourceActivity.UserAccountActivated(e.userAccountId().value(), kind(e));
  }

  private static AccountKind kind(UserAccountActivated e) {
    return switch (e.accountType()) {
      case SEEKER -> AccountKind.SEEKER;
      case EMPLOYER -> AccountKind.EMPLOYER;
      case STAFF -> AccountKind.STAFF;
    };
  }
}
