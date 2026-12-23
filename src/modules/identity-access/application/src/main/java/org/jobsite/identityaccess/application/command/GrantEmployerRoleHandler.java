package org.jobsite.identityaccess.application.command;

import java.util.Objects;
import org.jobsite.buildingblocks.application.CommandHandler;
import org.jobsite.buildingblocks.domain.Result;
import org.jobsite.identityaccess.application.command.support.IdentityToolkit;
import org.jobsite.identityaccess.domain.model.AccessEventType;
import org.jobsite.identityaccess.domain.model.AccountStatus;
import org.jobsite.identityaccess.domain.model.CallerKind;
import org.jobsite.identityaccess.domain.model.IdentityAccessErrors;
import org.jobsite.identityaccess.domain.model.RoleAssignmentPolicy;
import org.jobsite.identityaccess.domain.model.UserAccount;

/**
 * {@link GrantEmployerRoleCommand} (AC-BC01-35, INV-BC01-20, Q-BC01-P12): one employer role at a
 * time; the role already held is a Success no-op; the account must be ACTIVE or LOCKED. The actor
 * is the caller of the message context.
 */
public final class GrantEmployerRoleHandler
    implements CommandHandler<GrantEmployerRoleCommand, Void> {

  private final IdentityToolkit kit;

  public GrantEmployerRoleHandler(IdentityToolkit kit) {
    this.kit = Objects.requireNonNull(kit, "kit");
  }

  @Override
  public Class<GrantEmployerRoleCommand> commandType() {
    return GrantEmployerRoleCommand.class;
  }

  @Override
  public Result<Void> handle(GrantEmployerRoleCommand c) {
    Result<UserAccount> found = kit.find(c.target());
    if (found.isFailure()) {
      return Result.failure(found.error());
    }
    UserAccount account = found.value();
    Result<Void> allowed =
        RoleAssignmentPolicy.canAssign(
            account.accountType(), account.roles(), c.role(), CallerKind.EMPLOYER_MEMBERSHIP);
    if (allowed.isFailure()) {
      return allowed;
    }
    if (account.status() != AccountStatus.ACTIVE && account.status() != AccountStatus.LOCKED) {
      return Result.failure(IdentityAccessErrors.invalidTransition());
    }
    if (account.grantRole(c.role())) {
      kit.accounts().save(account);
      kit.accessLog().success(AccessEventType.ROLE_ASSIGNED, account.id(), kit.callerAccountId());
    }
    return Result.success();
  }
}
