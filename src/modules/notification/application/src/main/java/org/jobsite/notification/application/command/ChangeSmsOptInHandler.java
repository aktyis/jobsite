package org.jobsite.notification.application.command;

import java.util.Objects;
import java.util.Optional;
import org.jobsite.buildingblocks.application.CommandHandler;
import org.jobsite.buildingblocks.domain.Result;
import org.jobsite.buildingblocks.sharedkernel.UserAccountId;
import org.jobsite.notification.domain.model.NotificationErrors;
import org.jobsite.notification.domain.model.NotificationPreferences;
import org.jobsite.notification.domain.model.RecipientContact;

/** US-70: opting in needs a verified mobile number; opting out is always possible. */
public final class ChangeSmsOptInHandler implements CommandHandler<ChangeSmsOptIn, Void> {

  private final CommandDependencies d;

  public ChangeSmsOptInHandler(CommandDependencies deps) {
    this.d = Objects.requireNonNull(deps, "deps");
  }

  @Override
  public Class<ChangeSmsOptIn> commandType() {
    return ChangeSmsOptIn.class;
  }

  @Override
  public Result<Void> handle(ChangeSmsOptIn command) {
    UserAccountId user = command.actor().userAccountId();
    d.lock().lock(user);
    if (command.optIn()) {
      Result<Optional<RecipientContact>> contact = d.contacts().find(user);
      if (contact.isFailure()) {
        return Result.failure(NotificationErrors.lookupUnavailable());
      }
      boolean confirmed =
          contact
              .value()
              .map(c -> c.mobileVerified() && c.mobile() != null && !c.mobile().isBlank())
              .orElse(false);
      if (!confirmed) {
        return Result.failure(NotificationErrors.mobileNotConfirmed());
      }
    }
    NotificationPreferences prefs =
        d.preferences().find(user).orElseGet(() -> NotificationPreferences.initial(user));
    prefs.changeSmsOptIn(command.optIn(), d.clock().instant());
    d.preferences().save(prefs);
    return Result.success();
  }
}
