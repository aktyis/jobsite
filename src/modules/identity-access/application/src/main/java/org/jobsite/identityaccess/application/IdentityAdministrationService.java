package org.jobsite.identityaccess.application;

import java.util.List;
import java.util.Objects;
import org.jobsite.buildingblocks.application.CommandBus;
import org.jobsite.buildingblocks.application.QueryBus;
import org.jobsite.buildingblocks.domain.Result;
import org.jobsite.buildingblocks.sharedkernel.Role;
import org.jobsite.buildingblocks.sharedkernel.UserAccountId;
import org.jobsite.identityaccess.application.command.AssignRoleCommand;
import org.jobsite.identityaccess.application.command.DisableUserAccountCommand;
import org.jobsite.identityaccess.application.command.EnableUserAccountCommand;
import org.jobsite.identityaccess.application.command.RevokeRoleCommand;
import org.jobsite.identityaccess.application.command.TriggerPasswordResetCommand;
import org.jobsite.identityaccess.application.command.UnlockAccountCommand;
import org.jobsite.identityaccess.application.query.GetAccessHistory;
import org.jobsite.identityaccess.contracts.api.AccessLogEntryView;
import org.jobsite.identityaccess.contracts.api.IdentityAdministration;

/** {@link IdentityAdministration} over the buses (K-47 provider rule, Phase2_Checklist S5). */
final class IdentityAdministrationService implements IdentityAdministration {

  private final CommandBus commands;
  private final QueryBus queries;

  IdentityAdministrationService(CommandBus commands, QueryBus queries) {
    this.commands = Objects.requireNonNull(commands, "commands");
    this.queries = Objects.requireNonNull(queries, "queries");
  }

  @Override
  public Result<Void> triggerPasswordReset(UserAccountId target, UserAccountId actingAdmin) {
    return commands.send(new TriggerPasswordResetCommand(target, actingAdmin));
  }

  @Override
  public Result<Void> unlockAccount(UserAccountId target, UserAccountId actingAdmin) {
    return commands.send(new UnlockAccountCommand(target, actingAdmin));
  }

  @Override
  public Result<Void> disableUserAccount(
      UserAccountId target, UserAccountId actingAdmin, String reasonCode) {
    return commands.send(new DisableUserAccountCommand(target, actingAdmin, reasonCode));
  }

  @Override
  public Result<Void> enableUserAccount(UserAccountId target, UserAccountId actingAdmin) {
    return commands.send(new EnableUserAccountCommand(target, actingAdmin));
  }

  @Override
  public Result<Void> assignRole(UserAccountId target, Role role, UserAccountId actingAdmin) {
    return commands.send(new AssignRoleCommand(target, role, actingAdmin));
  }

  @Override
  public Result<Void> revokeRole(UserAccountId target, Role role, UserAccountId actingAdmin) {
    return commands.send(new RevokeRoleCommand(target, role, actingAdmin));
  }

  @Override
  public List<AccessLogEntryView> recentAccessHistory(UserAccountId target, int limit) {
    Result<List<AccessLogEntryView>> r = queries.ask(new GetAccessHistory(target, limit));
    return r.isSuccess() ? r.value() : List.of();
  }
}
