package org.jobsite.identityaccess.application.command;

import java.util.Objects;
import org.jobsite.buildingblocks.application.CommandHandler;
import org.jobsite.buildingblocks.domain.Result;
import org.jobsite.identityaccess.application.command.support.IdentityToolkit;
import org.jobsite.identityaccess.domain.model.AccessEventType;
import org.jobsite.identityaccess.domain.model.CallerKind;
import org.jobsite.identityaccess.domain.model.RoleAssignmentPolicy;
import org.jobsite.identityaccess.domain.model.UserAccount;

/** {@link RevokeRoleCommand} (AC-BC01-27, 28, 29): a role not held is a no-op. */
public final class RevokeRoleHandler implements CommandHandler<RevokeRoleCommand, Void> {

  private final IdentityToolkit kit;

  public RevokeRoleHandler(IdentityToolkit kit) {
    this.kit = Objects.requireNonNull(kit, "kit");
  }

  @Override
  public Class<RevokeRoleCommand> commandType() {
    return RevokeRoleCommand.class;
  }

  @Override
  public Result<Void> handle(RevokeRoleCommand c) {
    Result<UserAccount> found = kit.find(c.target());
    if (found.isFailure()) {
      return Result.failure(found.error());
    }
    UserAccount account = found.value();
    Result<Void> allowed =
        RoleAssignmentPolicy.canAssign(
            account.accountType(), account.roles(), c.role(), CallerKind.ADMIN);
    if (allowed.isFailure()) {
      return allowed;
    }
    if (account.revokeRole(c.role())) {
      kit.accounts().save(account);
      kit.accessLog().success(AccessEventType.ROLE_REVOKED, account.id(), c.actingAdmin());
    }
    return Result.success();
  }
}
