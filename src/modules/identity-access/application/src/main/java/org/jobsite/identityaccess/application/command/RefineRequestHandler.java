package org.jobsite.identityaccess.application.command;

import java.util.Objects;
import java.util.Optional;
import java.util.UUID;
import org.jobsite.buildingblocks.application.CommandHandler;
import org.jobsite.buildingblocks.domain.Error;
import org.jobsite.buildingblocks.domain.Result;
import org.jobsite.buildingblocks.sharedkernel.Actor;
import org.jobsite.buildingblocks.sharedkernel.UserAccountId;
import org.jobsite.identityaccess.application.command.support.IdentityToolkit;
import org.jobsite.identityaccess.application.command.support.SessionGuard;
import org.jobsite.identityaccess.domain.model.AccountStatus;
import org.jobsite.identityaccess.domain.model.IdentityAccessErrors;
import org.jobsite.identityaccess.domain.model.SessionId;
import org.jobsite.identityaccess.domain.model.UserAccount;
import org.jobsite.identityaccess.domain.model.UserSession;

/**
 * {@link RefineRequestCommand}: the account's current roles replace the token's roles (AC-BC01-28);
 * a session reference must name a live session of the same account, which is touched (AC-BC01-16)
 * or, when idle-expired, ended with {@code SESSION_EXPIRED} (AC-BC01-15). An unknown, disabled or
 * purged account is unauthenticated.
 */
public final class RefineRequestHandler implements CommandHandler<RefineRequestCommand, Actor> {

  /** Kernel code for a 401 without a module reason (Foundations §9.1). */
  static final String UNAUTHENTICATED = "COMMON_UNAUTHENTICATED";

  private final IdentityToolkit kit;
  private final SessionGuard guard;

  public RefineRequestHandler(IdentityToolkit kit) {
    this.kit = Objects.requireNonNull(kit, "kit");
    this.guard = new SessionGuard(kit);
  }

  @Override
  public Class<RefineRequestCommand> commandType() {
    return RefineRequestCommand.class;
  }

  @Override
  public Result<Actor> handle(RefineRequestCommand c) {
    UserAccountId id = c.actor() == null ? null : c.actor().userAccountId();
    Optional<UserAccount> found = id == null ? Optional.empty() : kit.accounts().findById(id);
    if (found.isEmpty()
        || (found.get().status() != AccountStatus.ACTIVE
            && found.get().status() != AccountStatus.LOCKED)) {
      return Result.failure(Error.unauthenticated(UNAUTHENTICATED, "Authentication is required."));
    }
    UserAccount account = found.get();
    if (c.sessionRef() != null && !c.sessionRef().isBlank()) {
      Optional<SessionId> sessionId = parse(c.sessionRef());
      if (sessionId.isEmpty()) {
        return Result.failure(IdentityAccessErrors.sessionExpired());
      }
      Result<UserSession> live = guard.live(sessionId.get());
      if (live.isFailure()) {
        return Result.failure(live.error());
      }
      UserSession session = live.value();
      if (!session.userAccountId().equals(id)) {
        return Result.failure(IdentityAccessErrors.sessionExpired());
      }
      session.touch(kit.settings().session(), kit.now());
      kit.sessions().save(session);
    }
    return Result.success(Actor.user(id, account.roles(), c.actor().mfaVerified()));
  }

  private static Optional<SessionId> parse(String text) {
    try {
      return Optional.of(new SessionId(UUID.fromString(text.trim())));
    } catch (IllegalArgumentException e) {
      return Optional.empty();
    }
  }
}
