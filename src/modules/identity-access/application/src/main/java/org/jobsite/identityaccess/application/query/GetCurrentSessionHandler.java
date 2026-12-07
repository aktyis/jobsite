package org.jobsite.identityaccess.application.query;

import java.util.Objects;
import org.jobsite.buildingblocks.application.QueryHandler;
import org.jobsite.buildingblocks.domain.Result;
import org.jobsite.identityaccess.application.command.support.IdentityToolkit;
import org.jobsite.identityaccess.application.command.support.SessionGuard;
import org.jobsite.identityaccess.domain.model.SessionPolicy;
import org.jobsite.identityaccess.domain.model.UserSession;

/** {@link GetCurrentSession}: roles are read from the account now (AC-BC01-28). */
public final class GetCurrentSessionHandler
    implements QueryHandler<GetCurrentSession, SessionView> {

  private final IdentityToolkit kit;
  private final SessionGuard guard;

  public GetCurrentSessionHandler(IdentityToolkit kit) {
    this.kit = Objects.requireNonNull(kit, "kit");
    this.guard = new SessionGuard(kit);
  }

  @Override
  public Class<GetCurrentSession> queryType() {
    return GetCurrentSession.class;
  }

  @Override
  public Result<SessionView> handle(GetCurrentSession query) {
    return guard.live(query.sessionId()).map(s -> view(kit, s, kit.settings().session()));
  }

  /** The view of a live session. */
  public static SessionView view(IdentityToolkit kit, UserSession session, SessionPolicy policy) {
    return new SessionView(
        session.userAccountId(),
        kit.accounts()
            .findById(session.userAccountId())
            .map(a -> a.roles())
            .orElse(java.util.Set.of()),
        session.idleExpiresAt(),
        policy.warnAt(session.idleExpiresAt()));
  }
}
