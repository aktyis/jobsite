package org.jobsite.identityaccess.application.command;

import java.util.Objects;
import org.jobsite.buildingblocks.application.CommandHandler;
import org.jobsite.buildingblocks.domain.Result;
import org.jobsite.identityaccess.application.command.support.IdentityToolkit;
import org.jobsite.identityaccess.domain.model.AccessEventType;
import org.jobsite.identityaccess.domain.model.AccessOutcome;
import org.jobsite.identityaccess.domain.model.AccountStatus;
import org.jobsite.identityaccess.domain.model.IdentityAccessErrors;
import org.jobsite.identityaccess.domain.model.SessionEndReason;
import org.jobsite.identityaccess.domain.model.UserAccount;

/**
 * {@link DisableUserAccountCommand} (AC-BC01-36, Saga 6/7): IdP first (trace risk 12), then the
 * account, its open sessions and {@code ACCOUNT_DISABLED}. A DISABLED account → Success, no change.
 */
public final class DisableUserAccountHandler
    implements CommandHandler<DisableUserAccountCommand, Void> {

  private final IdentityToolkit kit;

  public DisableUserAccountHandler(IdentityToolkit kit) {
    this.kit = Objects.requireNonNull(kit, "kit");
  }

  @Override
  public Class<DisableUserAccountCommand> commandType() {
    return DisableUserAccountCommand.class;
  }

  @Override
  public Result<Void> handle(DisableUserAccountCommand c) {
    Result<UserAccount> found = kit.find(c.target());
    if (found.isFailure()) {
      return Result.failure(found.error());
    }
    UserAccount account = found.value();
    if (account.status() == AccountStatus.DISABLED) {
      return Result.success();
    }
    if (account.status() != AccountStatus.ACTIVE && account.status() != AccountStatus.LOCKED) {
      return Result.failure(IdentityAccessErrors.invalidTransition());
    }
    Result<Void> idp =
        Result.firstFailure(
            kit.idp().disableUser(account.id()), kit.idp().revokeSessions(account.id()));
    if (idp.isFailure()) {
      return idp;
    }
    Result<Boolean> disabled = account.disable();
    if (disabled.isFailure()) {
      return Result.failure(disabled.error());
    }
    kit.accounts().save(account);
    kit.sessions().findOpenOf(account.id()).stream()
        .filter(s -> s.end(SessionEndReason.REVOKED, kit.now()))
        .forEach(kit.sessions()::save);
    kit.accessLog()
        .append(
            AccessEventType.ACCOUNT_DISABLED,
            account.id(),
            c.actingAdmin(),
            null,
            null,
            AccessOutcome.SUCCESS,
            reasonCodeOf(c.reasonCode()));
    return Result.success();
  }

  /** Arch N-8: only an error-code shaped reason ({@code [A-Z0-9_]{1,64}}) reaches the log. */
  static String reasonCodeOf(String reason) {
    return reason != null && reason.matches("[A-Z0-9_]{1,64}") ? reason : null;
  }
}
