package org.jobsite.identityaccess.application;

import java.util.Objects;
import org.jobsite.buildingblocks.application.CommandBus;
import org.jobsite.buildingblocks.domain.Result;
import org.jobsite.buildingblocks.sharedkernel.Role;
import org.jobsite.buildingblocks.sharedkernel.UserAccountId;
import org.jobsite.identityaccess.application.command.CreateUserAccountCommand;
import org.jobsite.identityaccess.application.command.DeleteUnactivatedAccountCommand;
import org.jobsite.identityaccess.application.command.GrantEmployerRoleCommand;
import org.jobsite.identityaccess.application.command.RevokeEmployerRoleCommand;
import org.jobsite.identityaccess.contracts.api.CreateUserAccountRequest;
import org.jobsite.identityaccess.contracts.api.IdentityProvider;

/** {@link IdentityProvider} over the buses (K-47 provider rule, Phase2_Checklist S5). */
final class IdentityProviderService implements IdentityProvider {

  private final CommandBus commands;

  IdentityProviderService(CommandBus commands) {
    this.commands = Objects.requireNonNull(commands, "commands");
  }

  @Override
  public Result<UserAccountId> createUserAccount(CreateUserAccountRequest r) {
    return commands.send(
        new CreateUserAccountCommand(
            r.accountType(),
            r.initialRole(),
            r.email(),
            r.mobile(),
            r.password(),
            r.preferredLanguage()));
  }

  @Override
  public Result<Void> deleteUnactivatedAccount(UserAccountId id) {
    return commands.send(new DeleteUnactivatedAccountCommand(id));
  }

  @Override
  public Result<Void> grantEmployerRole(UserAccountId target, Role role) {
    return commands.send(new GrantEmployerRoleCommand(target, role));
  }

  @Override
  public Result<Void> revokeEmployerRole(UserAccountId target, Role role) {
    return commands.send(new RevokeEmployerRoleCommand(target, role));
  }
}
