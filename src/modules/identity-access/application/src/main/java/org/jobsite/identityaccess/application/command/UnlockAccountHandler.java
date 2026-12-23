package org.jobsite.identityaccess.application.command;

import java.util.Objects;
import org.jobsite.buildingblocks.application.CommandHandler;
import org.jobsite.buildingblocks.domain.Result;
import org.jobsite.identityaccess.application.command.support.IdentityToolkit;
import org.jobsite.identityaccess.domain.model.AccessEventType;
import org.jobsite.identityaccess.domain.model.UserAccount;

/** {@link UnlockAccountCommand} (AC-BC01-25): takes effect at once. */
public final class UnlockAccountHandler implements CommandHandler<UnlockAccountCommand, Void> {

  private final IdentityToolkit kit;

  public UnlockAccountHandler(IdentityToolkit kit) {
    this.kit = Objects.requireNonNull(kit, "kit");
  }

  @Override
  public Class<UnlockAccountCommand> commandType() {
    return UnlockAccountCommand.class;
  }

  @Override
  public Result<Void> handle(UnlockAccountCommand c) {
    Result<UserAccount> found = kit.find(c.target());
    if (found.isFailure()) {
      return Result.failure(found.error());
    }
    Result<Void> unlocked = found.value().unlock();
    if (unlocked.isFailure()) {
      return unlocked;
    }
    kit.accounts().save(found.value());
    kit.accessLog().success(AccessEventType.ACCOUNT_UNLOCKED, c.target(), c.actingAdmin());
    return Result.success();
  }
}
