package org.jobsite.identityaccess.application.command;

import java.util.Objects;
import org.jobsite.buildingblocks.application.CommandHandler;
import org.jobsite.buildingblocks.domain.Result;
import org.jobsite.identityaccess.application.command.support.IdentityToolkit;
import org.jobsite.identityaccess.domain.model.AccessEventType;
import org.jobsite.identityaccess.domain.model.SessionEndReason;

/** {@link LogOutCommand}: ends an open session and logs {@code LOGOUT}; else a no-op. */
public final class LogOutHandler implements CommandHandler<LogOutCommand, Void> {

  private final IdentityToolkit kit;

  public LogOutHandler(IdentityToolkit kit) {
    this.kit = Objects.requireNonNull(kit, "kit");
  }

  @Override
  public Class<LogOutCommand> commandType() {
    return LogOutCommand.class;
  }

  @Override
  public Result<Void> handle(LogOutCommand c) {
    if (c.sessionId() == null) {
      return Result.success();
    }
    kit.sessions()
        .findById(c.sessionId())
        .filter(s -> s.end(SessionEndReason.LOGOUT, kit.now()))
        .ifPresent(s -> {
          kit.sessions().save(s);
          kit.accessLog().success(AccessEventType.LOGOUT, s.userAccountId(), null);
        });
    return Result.success();
  }
}
