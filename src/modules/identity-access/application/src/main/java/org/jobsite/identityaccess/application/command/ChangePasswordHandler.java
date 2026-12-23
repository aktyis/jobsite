package org.jobsite.identityaccess.application.command;

import java.util.Objects;
import org.jobsite.buildingblocks.application.CommandHandler;
import org.jobsite.buildingblocks.domain.Result;
import org.jobsite.identityaccess.application.command.support.IdentityToolkit;
import org.jobsite.identityaccess.application.command.support.Mappings;
import org.jobsite.identityaccess.domain.model.AccessEventType;
import org.jobsite.identityaccess.domain.model.IdentityAccessErrors;
import org.jobsite.identityaccess.domain.model.RawPassword;
import org.jobsite.identityaccess.domain.model.SessionEndReason;
import org.jobsite.identityaccess.domain.model.UserAccount;
import org.jobsite.identityaccess.domain.model.UserSession;

/** {@link ChangePasswordCommand} (AC-BC01-13, 33): current password, then the current policy. */
public final class ChangePasswordHandler implements CommandHandler<ChangePasswordCommand, Void> {

  private final IdentityToolkit kit;

  public ChangePasswordHandler(IdentityToolkit kit) {
    this.kit = Objects.requireNonNull(kit, "kit");
  }

  @Override
  public Class<ChangePasswordCommand> commandType() {
    return ChangePasswordCommand.class;
  }

  @Override
  public Result<Void> handle(ChangePasswordCommand c) {
    Result<UserAccount> account = kit.accountOf(c.actor());
    if (account.isFailure()) {
      return Result.failure(account.error());
    }
    Result<Void> current =
        kit.idp().verifyPassword(account.value().id(), new RawPassword(c.currentPassword()));
    if (current.isFailure()) {
      return Result.failure(
          Mappings.idpError(current.error(), IdentityAccessErrors.invalidCredentials()));
    }
    RawPassword next = new RawPassword(c.newPassword());
    Result<Void> policy = kit.settings().password().check(next);
    if (policy.isFailure()) {
      return policy;
    }
    Result<Void> set = kit.idp().setPassword(account.value().id(), next);
    if (set.isFailure()) {
      return set;
    }
    for (UserSession session : kit.sessions().findOpenOf(account.value().id())) {
      boolean keep =
          c.currentSessionRef() != null
              && session.id().value().toString().equals(c.currentSessionRef().trim());
      if (!keep && session.end(SessionEndReason.REVOKED, kit.now())) {
        kit.sessions().save(session);
      }
    }
    kit.accessLog().success(AccessEventType.PASSWORD_CHANGED, account.value().id(), null);
    return Result.success();
  }
}
