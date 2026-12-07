package org.jobsite.identityaccess.application.command;

import java.util.Objects;
import org.jobsite.buildingblocks.application.CommandHandler;
import org.jobsite.buildingblocks.domain.Result;
import org.jobsite.identityaccess.application.command.support.IdentityToolkit;
import org.jobsite.identityaccess.domain.model.AccessEventType;
import org.jobsite.identityaccess.domain.model.CallerKind;
import org.jobsite.identityaccess.domain.model.RoleAssignmentPolicy;
import org.jobsite.identityaccess.domain.model.UserAccount;

/** {@link AssignRoleCommand} (AC-BC01-27, 28, 29; INV-BC01-12; Q-BC01-P10). */
public final class AssignRoleHandler implements CommandHandler<AssignRoleCommand, Void> {

  private final IdentityToolkit kit;

  public AssignRoleHandler(IdentityToolkit kit) {
    this.kit = Objects.requireNonNull(kit, "kit");
  }

  @Override
  public Class<AssignRoleCommand> commandType() {
    return AssignRoleCommand.class;
  }

  @Override
  public Result<Void> handle(AssignRoleCommand c) {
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
    if (account.grantRole(c.role())) {
      kit.accounts().save(account);
      kit.accessLog().success(AccessEventType.ROLE_ASSIGNED, account.id(), c.actingAdmin());
    }
    return Result.success();
  }
}
