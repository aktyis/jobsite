package org.jobsite.activitytracking.application.subscriber;

import org.jobsite.activitytracking.application.command.TrackActivityService;
import org.jobsite.activitytracking.domain.model.SourceActivity;
import org.jobsite.identityaccess.contracts.events.AccountLocked;

/** Records {@code AccountLocked} as an activity (package §5.4). */
public final class OnAccountLocked extends TrackingSubscriber<AccountLocked> {

  public OnAccountLocked(TrackActivityService service) {
    super(AccountLocked.class, "OnAccountLocked", service);
  }

  @Override
  protected SourceActivity translate(AccountLocked e) {
    return new SourceActivity.AccountLocked(e.userAccountId().value(), null);
  }
}
