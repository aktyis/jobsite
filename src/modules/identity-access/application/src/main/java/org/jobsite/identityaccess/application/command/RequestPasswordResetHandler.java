package org.jobsite.identityaccess.application.command;

import java.util.Objects;
import java.util.Optional;
import org.jobsite.buildingblocks.application.CommandHandler;
import org.jobsite.buildingblocks.domain.Result;
import org.jobsite.identityaccess.application.command.support.IdentityToolkit;
import org.jobsite.identityaccess.domain.model.AccessEventType;
import org.jobsite.identityaccess.domain.model.AccountStatus;
import org.jobsite.identityaccess.domain.model.UserAccount;

/**
 * {@link RequestPasswordResetCommand} (AC-BC01-17): always the same Success (INV-BC01-08); a code
 * goes only to the mobile of a known ACTIVE or LOCKED account within the resend limits.
 */
public final class RequestPasswordResetHandler
    implements CommandHandler<RequestPasswordResetCommand, Void> {

  private final IdentityToolkit kit;
  private final PasswordResets resets;

  public RequestPasswordResetHandler(IdentityToolkit kit) {
    this.kit = Objects.requireNonNull(kit, "kit");
    this.resets = new PasswordResets(kit);
  }

  @Override
  public Class<RequestPasswordResetCommand> commandType() {
    return RequestPasswordResetCommand.class;
  }

  @Override
  public Result<Void> handle(RequestPasswordResetCommand c) {
    Optional<UserAccount> found = kit.findByLoginName(c.loginName());
    if (found.isEmpty()) {
      return Result.success();
    }
    UserAccount account = found.get();
    boolean resettable =
        account.status() == AccountStatus.ACTIVE || account.status() == AccountStatus.LOCKED;
    if (!resettable || resets.mayIssue(account).isFailure()) {
      return Result.success();
    }
    resets.send(account);
    kit.accessLog().success(AccessEventType.PASSWORD_RESET_REQUESTED, account.id(), null);
    return Result.success();
  }
}
