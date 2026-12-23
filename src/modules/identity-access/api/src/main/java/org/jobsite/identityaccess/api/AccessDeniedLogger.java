package org.jobsite.identityaccess.api;

import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import jakarta.servlet.http.HttpServletResponseWrapper;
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
 * security filter chain; a logging failure never changes the response.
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
    // S3: runs before the security chain; the actor is captured when the 403 is written, while
    // the security context is still set (403s of the chain itself, e.g. AdminMfaFilter, included)
    ActorCapturingResponse wrapped = new ActorCapturingResponse(response);
    chain.doFilter(request, wrapped);
    if (response.getStatus() != HttpServletResponse.SC_FORBIDDEN) {
      return;
    }
    Actor actor = wrapped.actor != null ? wrapped.actor : safeActor();
    if (actor == null || actor.type() != ActorType.USER) {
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

  private Actor safeActor() {
    try {
      return currentUser.actor();
    } catch (RuntimeException e) {
      return null;
    }
  }

  /** Records the caller at the moment a 403 is set. */
  private final class ActorCapturingResponse extends HttpServletResponseWrapper {

    private Actor actor;

    ActorCapturingResponse(HttpServletResponse response) {
      super(response);
    }

    private void capture(int status) {
      if (status == SC_FORBIDDEN && actor == null) {
        actor = safeActor();
      }
    }

    @Override
    public void setStatus(int sc) {
      capture(sc);
      super.setStatus(sc);
    }

    @Override
    public void sendError(int sc) throws IOException {
      capture(sc);
      super.sendError(sc);
    }

    @Override
    public void sendError(int sc, String msg) throws IOException {
      capture(sc);
      super.sendError(sc, msg);
    }
  }
}
