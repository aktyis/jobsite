package org.jobsite.identityaccess.application.command;

import java.util.Objects;
import org.jobsite.buildingblocks.application.CommandHandler;
import org.jobsite.buildingblocks.domain.Error;
import org.jobsite.buildingblocks.domain.Result;
import org.jobsite.buildingblocks.sharedkernel.ActorType;
import org.jobsite.buildingblocks.sharedkernel.Role;
import org.jobsite.buildingblocks.sharedkernel.UserAccountId;
import org.jobsite.identityaccess.application.command.support.IdentityToolkit;

/** {@link CreateStaffAccountCommand} (AC-BC01-37): ADMIN only; logged with the admin as actor. */
public final class CreateStaffAccountHandler
    implements CommandHandler<CreateStaffAccountCommand, UserAccountId> {

  private final AccountProvisioning provisioning;

  public CreateStaffAccountHandler(IdentityToolkit kit) {
    this.provisioning = new AccountProvisioning(Objects.requireNonNull(kit, "kit"));
  }

  @Override
  public Class<CreateStaffAccountCommand> commandType() {
    return CreateStaffAccountCommand.class;
  }

  @Override
  public Result<UserAccountId> handle(CreateStaffAccountCommand c) {
    if (c.actor() == null || c.actor().type() != ActorType.USER || !c.actor().hasRole(Role.ADMIN)) {
      return Result.failure(
          Error.forbidden("COMMON_FORBIDDEN", "Only an administrator may create staff accounts."));
    }
    return provisioning.createStaff(
        c.email(), c.mobile(), c.roles(), c.preferredLanguage(), c.actor().userAccountId());
  }
}
