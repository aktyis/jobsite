package org.jobsite.identityaccess.application.command;

import java.util.Objects;
import org.jobsite.buildingblocks.application.CommandHandler;
import org.jobsite.buildingblocks.domain.Result;
import org.jobsite.identityaccess.application.command.support.IdentityToolkit;
import org.jobsite.identityaccess.domain.model.AccessEventType;
import org.jobsite.identityaccess.domain.model.AccountType;
import org.jobsite.identityaccess.domain.model.IdentityAccessErrors;
import org.jobsite.identityaccess.domain.model.RoleAssignmentPolicy;
import org.jobsite.identityaccess.domain.model.UserAccount;

/** {@link RevokeEmployerRoleCommand} (AC-BC01-35, Q-BC01-P11): a role not held is a no-op. */
public final class RevokeEmployerRoleHandler
    implements CommandHandler<RevokeEmployerRoleCommand, Void> {

  private final IdentityToolkit kit;

  public RevokeEmployerRoleHandler(IdentityToolkit kit) {
    this.kit = Objects.requireNonNull(kit, "kit");
  }

  @Override
  public Class<RevokeEmployerRoleCommand> commandType() {
    return RevokeEmployerRoleCommand.class;
  }

  @Override
  public Result<Void> handle(RevokeEmployerRoleCommand c) {
    Result<UserAccount> found = kit.find(c.target());
    if (found.isFailure()) {
      return Result.failure(found.error());
    }
    UserAccount account = found.value();
    if (c.role() == null
        || !RoleAssignmentPolicy.isEmployerRole(c.role())
        || account.accountType() != AccountType.EMPLOYER) {
      return Result.failure(IdentityAccessErrors.roleNotAssignable());
    }
    if (account.revokeRole(c.role())) {
      kit.accounts().save(account);
      kit.accessLog().success(AccessEventType.ROLE_REVOKED, account.id(), kit.callerAccountId());
    }
    return Result.success();
  }
}
