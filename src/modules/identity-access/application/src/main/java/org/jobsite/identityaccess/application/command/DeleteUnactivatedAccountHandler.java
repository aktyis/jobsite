package org.jobsite.identityaccess.application.command;

import java.util.Objects;
import java.util.Optional;
import org.jobsite.buildingblocks.application.CommandHandler;
import org.jobsite.buildingblocks.domain.Result;
import org.jobsite.identityaccess.application.command.support.IdentityToolkit;
import org.jobsite.identityaccess.domain.model.AccessEventType;
import org.jobsite.identityaccess.domain.model.UserAccount;

/** {@link DeleteUnactivatedAccountCommand} (AC-BC01-34): unknown id → Success (idempotent). */
public final class DeleteUnactivatedAccountHandler
    implements CommandHandler<DeleteUnactivatedAccountCommand, Void> {

  private final IdentityToolkit kit;

  public DeleteUnactivatedAccountHandler(IdentityToolkit kit) {
    this.kit = Objects.requireNonNull(kit, "kit");
  }

  @Override
  public Class<DeleteUnactivatedAccountCommand> commandType() {
    return DeleteUnactivatedAccountCommand.class;
  }

  @Override
  public Result<Void> handle(DeleteUnactivatedAccountCommand c) {
    Optional<UserAccount> found =
        c.userAccountId() == null ? Optional.empty() : kit.accounts().findById(c.userAccountId());
    if (found.isEmpty()) {
      return Result.success();
    }
    UserAccount account = found.get();
    Result<Void> deletable = account.assertDeletableUnactivated();
    if (deletable.isFailure()) {
      return deletable;
    }
    Result<Void> idp = kit.idp().deleteUser(account.id());
    if (idp.isFailure()) {
      return idp;
    }
    kit.otpChallenges().deleteAllOf(account.id());
    kit.accounts().delete(account.id());
    kit.accessLog().success(AccessEventType.UNACTIVATED_ACCOUNT_DELETED, account.id(), null);
    return Result.success();
  }
}
