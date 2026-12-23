package org.jobsite.identityaccess.application.command;

import java.util.Objects;
import org.jobsite.buildingblocks.application.CommandHandler;
import org.jobsite.buildingblocks.domain.Result;
import org.jobsite.identityaccess.application.command.support.IdentityToolkit;
import org.jobsite.identityaccess.domain.model.AccessEventType;
import org.jobsite.identityaccess.domain.model.AccountStatus;
import org.jobsite.identityaccess.domain.model.IdentityAccessErrors;
import org.jobsite.identityaccess.domain.model.UserAccount;

/** {@link TriggerPasswordResetCommand} (AC-BC01-25): sends at once, no resend limit. */
public final class TriggerPasswordResetHandler
    implements CommandHandler<TriggerPasswordResetCommand, Void> {

  private final IdentityToolkit kit;
  private final PasswordResets resets;

  public TriggerPasswordResetHandler(IdentityToolkit kit) {
    this.kit = Objects.requireNonNull(kit, "kit");
    this.resets = new PasswordResets(kit);
  }

  @Override
  public Class<TriggerPasswordResetCommand> commandType() {
    return TriggerPasswordResetCommand.class;
  }

  @Override
  public Result<Void> handle(TriggerPasswordResetCommand c) {
    Result<UserAccount> found = kit.find(c.target());
    if (found.isFailure()) {
      return Result.failure(found.error());
    }
    UserAccount account = found.value();
    if (account.status() == AccountStatus.PURGE_PENDING
        || account.status() == AccountStatus.PURGED
        || account.mobile() == null) {
      return Result.failure(IdentityAccessErrors.invalidTransition());
    }
    resets.send(account);
    kit.accessLog()
        .success(AccessEventType.PASSWORD_RESET_TRIGGERED_BY_ADMIN, account.id(), c.actingAdmin());
    return Result.success();
  }
}
