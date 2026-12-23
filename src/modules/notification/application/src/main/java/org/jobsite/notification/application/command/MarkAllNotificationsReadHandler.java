package org.jobsite.notification.application.command;

import java.time.Instant;
import java.util.List;
import java.util.Objects;
import org.jobsite.buildingblocks.application.CommandHandler;
import org.jobsite.buildingblocks.domain.Result;
import org.jobsite.buildingblocks.sharedkernel.UserAccountId;
import org.jobsite.notification.domain.model.InAppNotification;

/** US-69: marks every unread item of the caller and answers how many. */
public final class MarkAllNotificationsReadHandler
    implements CommandHandler<MarkAllNotificationsRead, Integer> {

  private final CommandDependencies d;

  public MarkAllNotificationsReadHandler(CommandDependencies deps) {
    this.d = Objects.requireNonNull(deps, "deps");
  }

  @Override
  public Class<MarkAllNotificationsRead> commandType() {
    return MarkAllNotificationsRead.class;
  }

  @Override
  public Result<Integer> handle(MarkAllNotificationsRead command) {
    UserAccountId user = command.actor().userAccountId();
    Instant now = d.clock().instant();
    List<InAppNotification> unread = d.inApp().findUnreadByRecipient(user);
    int marked = 0;
    for (InAppNotification item : unread) {
      if (item.markRead(user, now).isSuccess()) {
        d.inApp().save(item);
        marked++;
      }
    }
    return Result.success(marked);
  }
}
