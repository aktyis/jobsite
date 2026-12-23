package org.jobsite.notification.application.command;

import java.util.Objects;
import java.util.Optional;
import org.jobsite.buildingblocks.application.CommandHandler;
import org.jobsite.buildingblocks.domain.Result;
import org.jobsite.notification.domain.model.InAppNotification;
import org.jobsite.notification.domain.model.NotificationErrors;

/** US-69: soft delete of the caller's own item. */
public final class DeleteNotificationHandler implements CommandHandler<DeleteNotification, Void> {

  private final CommandDependencies d;

  public DeleteNotificationHandler(CommandDependencies deps) {
    this.d = Objects.requireNonNull(deps, "deps");
  }

  @Override
  public Class<DeleteNotification> commandType() {
    return DeleteNotification.class;
  }

  @Override
  public Result<Void> handle(DeleteNotification command) {
    Optional<InAppNotification> found = d.inApp().findById(command.id());
    if (found.isEmpty()) {
      return Result.failure(NotificationErrors.notFound());
    }
    Result<Void> deleted = found.get().delete(command.actor().userAccountId(), d.clock().instant());
    if (deleted.isFailure()) {
      return deleted;
    }
    d.inApp().save(found.get());
    return Result.success();
  }
}
