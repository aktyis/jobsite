package org.jobsite.notification.application.command;

import java.util.Map;
import java.util.Objects;
import org.jobsite.buildingblocks.application.CommandHandler;
import org.jobsite.buildingblocks.domain.Result;
import org.jobsite.buildingblocks.sharedkernel.UserAccountId;
import org.jobsite.notification.application.query.PreferencesViews;
import org.jobsite.notification.domain.model.NotificationPreferences;
import org.jobsite.notification.domain.model.NotificationType;
import org.jobsite.notification.domain.model.PreferencesView;
import org.jobsite.notification.domain.model.TypePreference;

/** US-68: a user changes the preferences of some types; one invalid change rejects all. */
public final class UpdateNotificationPreferencesHandler
    implements CommandHandler<UpdateNotificationPreferences, PreferencesView> {

  private final CommandDependencies d;

  public UpdateNotificationPreferencesHandler(CommandDependencies deps) {
    this.d = Objects.requireNonNull(deps, "deps");
  }

  @Override
  public Class<UpdateNotificationPreferences> commandType() {
    return UpdateNotificationPreferences.class;
  }

  @Override
  public Result<PreferencesView> handle(UpdateNotificationPreferences command) {
    UserAccountId user = command.actor().userAccountId();
    d.lock().lock(user);
    for (Map.Entry<NotificationType, TypePreference> change : command.changes().entrySet()) {
      Result<Void> valid =
          NotificationPreferences.check(
              change.getKey(), change.getValue(), d.policy().row(change.getKey()));
      if (valid.isFailure()) {
        return Result.failure(valid.error());
      }
    }
    NotificationPreferences prefs =
        d.preferences().find(user).orElseGet(() -> NotificationPreferences.initial(user));
    for (Map.Entry<NotificationType, TypePreference> change : command.changes().entrySet()) {
      Result<Void> applied =
          prefs.change(change.getKey(), change.getValue(), d.policy().row(change.getKey()));
      if (applied.isFailure()) {
        return Result.failure(applied.error());
      }
    }
    d.preferences().save(prefs);
    return Result.success(PreferencesViews.of(java.util.Optional.of(prefs), d.policy()));
  }
}
