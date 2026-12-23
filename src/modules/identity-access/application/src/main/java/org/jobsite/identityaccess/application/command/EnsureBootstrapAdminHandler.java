package org.jobsite.identityaccess.application.command;

import java.util.Objects;
import java.util.Set;
import org.jobsite.buildingblocks.application.CommandHandler;
import org.jobsite.buildingblocks.domain.Result;
import org.jobsite.buildingblocks.sharedkernel.Role;
import org.jobsite.identityaccess.application.command.support.IdentityToolkit;

/** {@link EnsureBootstrapAdminCommand} (AC-BC01-41): a no-op once any account holds ADMIN. */
public final class EnsureBootstrapAdminHandler
    implements CommandHandler<EnsureBootstrapAdminCommand, Void> {

  private final IdentityToolkit kit;
  private final AccountProvisioning provisioning;

  public EnsureBootstrapAdminHandler(IdentityToolkit kit) {
    this.kit = Objects.requireNonNull(kit, "kit");
    this.provisioning = new AccountProvisioning(kit);
  }

  @Override
  public Class<EnsureBootstrapAdminCommand> commandType() {
    return EnsureBootstrapAdminCommand.class;
  }

  @Override
  public Result<Void> handle(EnsureBootstrapAdminCommand c) {
    if (kit.accounts().existsWithRole(Role.ADMIN)) {
      return Result.success();
    }
    return provisioning
        .createStaff(c.email(), c.mobile(), Set.of(Role.ADMIN), c.preferredLanguage(), null)
        .map(id -> null);
  }
}
