package org.jobsite.identityaccess.application.command.support;

import java.util.Objects;
import java.util.Optional;
import org.jobsite.buildingblocks.domain.Result;
import org.jobsite.identityaccess.domain.model.AccessEventType;
import org.jobsite.identityaccess.domain.model.IdentityAccessErrors;
import org.jobsite.identityaccess.domain.model.SessionEndReason;
import org.jobsite.identityaccess.domain.model.SessionId;
import org.jobsite.identityaccess.domain.model.UserSession;

/**
 * Loads a live session: unknown or ended → {@code SESSION_EXPIRED}; idle-expired → ended {@code
 * IDLE_TIMEOUT} with {@code SESSION_EXPIRED} logged in an {@link IndependentUnit}, then {@code
 * SESSION_EXPIRED} (INV-BC01-10).
 */
public final class SessionGuard {

  private final IdentityToolkit kit;

  public SessionGuard(IdentityToolkit kit) {
    this.kit = Objects.requireNonNull(kit, "kit");
  }

  public Result<UserSession> live(SessionId id) {
    Optional<UserSession> found = id == null ? Optional.empty() : kit.sessions().findById(id);
    if (found.isEmpty() || found.get().endedAt() != null) {
      return Result.failure(IdentityAccessErrors.sessionExpired());
    }
    UserSession session = found.get();
    if (session.isIdleExpired(kit.now())) {
      kit.independent()
          .run(() -> {
            UserSession fresh = kit.sessions().findById(id).orElse(session);
            if (fresh.end(SessionEndReason.IDLE_TIMEOUT, kit.now())) {
              kit.sessions().save(fresh);
              kit.accessLog().success(AccessEventType.SESSION_EXPIRED, fresh.userAccountId(), null);
            }
          });
      return Result.failure(IdentityAccessErrors.sessionExpired());
    }
    return Result.success(session);
  }
}
