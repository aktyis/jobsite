package org.jobsite.identityaccess.api;

import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;
import java.util.Objects;
import org.jobsite.buildingblocks.application.CommandBus;
import org.jobsite.buildingblocks.infrastructure.web.CommonCodes;
import org.jobsite.buildingblocks.sharedkernel.Actor;
import org.jobsite.buildingblocks.sharedkernel.ActorType;
import org.jobsite.buildingblocks.sharedkernel.CurrentUser;
import org.jobsite.identityaccess.application.command.RecordPermissionDeniedCommand;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.web.filter.OncePerRequestFilter;

/**
 * Logs every 403 answered to an authenticated user, from any module, as {@code PERMISSION_DENIED}
 * with time, user, source IP and the error code (§12, AC-BC01-21, Q-BC01-P04). Runs inside the
 * security filter chain's context; a logging failure never changes the response.
 */
public class AccessDeniedLogger extends OncePerRequestFilter {

  private static final Logger LOG = LoggerFactory.getLogger(AccessDeniedLogger.class);

  private final CommandBus commands;
  private final CurrentUser currentUser;

  public AccessDeniedLogger(CommandBus commands, CurrentUser currentUser) {
    this.commands = Objects.requireNonNull(commands, "commands");
    this.currentUser = Objects.requireNonNull(currentUser, "currentUser");
  }

  @Override
  protected void doFilterInternal(
      HttpServletRequest request, HttpServletResponse response, FilterChain chain)
      throws ServletException, IOException {
    chain.doFilter(request, response);
    if (response.getStatus() != HttpServletResponse.SC_FORBIDDEN) {
      return;
    }
    Actor actor = currentUser.actor();
    if (actor.type() != ActorType.USER) {
      return;
    }
    String code =
        actor.isAdministrative() && !actor.mfaVerified()
            ? CommonCodes.MFA_REQUIRED
            : CommonCodes.FORBIDDEN;
    try {
      commands.send(
          new RecordPermissionDeniedCommand(
              actor.userAccountId(),
              IdentityAccessHttp.sourceIp(request),
              IdentityAccessHttp.userAgent(request),
              code));
    } catch (RuntimeException e) {
      LOG.warn("PERMISSION_DENIED not logged: {}", e.getClass().getName());
    }
  }
}
