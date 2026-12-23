package org.jobsite.identityaccess.infrastructure.adapter;

import java.util.Objects;
import java.util.Optional;
import org.jobsite.buildingblocks.application.CommandBus;
import org.jobsite.buildingblocks.domain.Result;
import org.jobsite.buildingblocks.infrastructure.security.AuthenticatedRequestRefiner;
import org.jobsite.buildingblocks.sharedkernel.Actor;
import org.jobsite.identityaccess.application.command.RefineRequestCommand;

/**
 * The IAM {@link AuthenticatedRequestRefiner} (BC-01 C-1; OIDC mode): current roles from the
 * account and the idle-session check on every authenticated request ({@link RefineRequestCommand}).
 */
public class IdentitySessionRefiner implements AuthenticatedRequestRefiner {

  private final CommandBus commands;

  public IdentitySessionRefiner(CommandBus commands) {
    this.commands = Objects.requireNonNull(commands, "commands");
  }

  @Override
  public Result<Actor> refine(Actor fromCredentials, Optional<String> sessionRef) {
    return commands.send(new RefineRequestCommand(fromCredentials, sessionRef.orElse(null)));
  }
}
