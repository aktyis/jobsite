package org.jobsite.notification.application.command;

import java.util.Objects;
import java.util.Optional;
import org.jobsite.buildingblocks.application.CommandHandler;
import org.jobsite.buildingblocks.domain.Result;
import org.jobsite.notification.domain.model.InAppNotification;
import org.jobsite.notification.domain.model.NotificationErrors;

/** US-69: reading marks once; another user's item is NOT_FOUND. */
public final class MarkNotificationReadHandler
    implements CommandHandler<MarkNotificationRead, Void> {

  private final CommandDependencies d;

  public MarkNotificationReadHandler(CommandDependencies deps) {
    this.d = Objects.requireNonNull(deps, "deps");
  }

  @Override
  public Class<MarkNotificationRead> commandType() {
    return MarkNotificationRead.class;
  }

  @Override
  public Result<Void> handle(MarkNotificationRead command) {
    Optional<InAppNotification> found = d.inApp().findById(command.id());
    if (found.isEmpty()) {
      return Result.failure(NotificationErrors.notFound());
    }
    Result<Void> marked =
        found.get().markRead(command.actor().userAccountId(), d.clock().instant());
    if (marked.isFailure()) {
      return marked;
    }
    d.inApp().save(found.get());
    return Result.success();
  }
}
