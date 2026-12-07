package org.jobsite.identityaccess.application.command;

import java.util.Objects;
import org.jobsite.buildingblocks.application.CommandHandler;
import org.jobsite.buildingblocks.domain.Result;
import org.jobsite.identityaccess.application.command.support.IdentityToolkit;
import org.jobsite.identityaccess.domain.model.AccessEventType;
import org.jobsite.identityaccess.domain.model.AccountStatus;
import org.jobsite.identityaccess.domain.model.IdentityAccessErrors;
import org.jobsite.identityaccess.domain.model.UserAccount;

/** {@link EnableUserAccountCommand} (AC-BC01-36): ACTIVE or LOCKED → Success, no change. */
public final class EnableUserAccountHandler
    implements CommandHandler<EnableUserAccountCommand, Void> {

  private final IdentityToolkit kit;

  public EnableUserAccountHandler(IdentityToolkit kit) {
    this.kit = Objects.requireNonNull(kit, "kit");
  }

  @Override
  public Class<EnableUserAccountCommand> commandType() {
    return EnableUserAccountCommand.class;
  }

  @Override
  public Result<Void> handle(EnableUserAccountCommand c) {
    Result<UserAccount> found = kit.find(c.target());
    if (found.isFailure()) {
      return Result.failure(found.error());
    }
    UserAccount account = found.value();
    if (account.status() == AccountStatus.ACTIVE || account.status() == AccountStatus.LOCKED) {
      return Result.success();
    }
    if (account.status() != AccountStatus.DISABLED) {
      return Result.failure(IdentityAccessErrors.invalidTransition());
    }
    Result<Void> idp = kit.idp().enableUser(account.id());
    if (idp.isFailure()) {
      return idp;
    }
    Result<Boolean> enabled = account.enable();
    if (enabled.isFailure()) {
      return Result.failure(enabled.error());
    }
    kit.accounts().save(account);
    kit.accessLog().success(AccessEventType.ACCOUNT_ENABLED, account.id(), c.actingAdmin());
    return Result.success();
  }
}
