package org.jobsite.identityaccess.application.command;

import java.util.Objects;
import org.jobsite.buildingblocks.application.CommandHandler;
import org.jobsite.buildingblocks.domain.Result;
import org.jobsite.identityaccess.application.command.support.IdentityToolkit;
import org.jobsite.identityaccess.application.command.support.SessionGuard;
import org.jobsite.identityaccess.application.query.GetCurrentSessionHandler;
import org.jobsite.identityaccess.application.query.SessionView;
import org.jobsite.identityaccess.domain.model.IdentityAccessErrors;
import org.jobsite.identityaccess.domain.model.SessionPolicy;
import org.jobsite.identityaccess.domain.model.UserSession;

/** {@link ExtendSessionCommand} (AC-BC01-16): idle expiry = now + the current idle timeout. */
public final class ExtendSessionHandler
    implements CommandHandler<ExtendSessionCommand, SessionView> {

  private final IdentityToolkit kit;
  private final SessionGuard guard;

  public ExtendSessionHandler(IdentityToolkit kit) {
    this.kit = Objects.requireNonNull(kit, "kit");
    this.guard = new SessionGuard(kit);
  }

  @Override
  public Class<ExtendSessionCommand> commandType() {
    return ExtendSessionCommand.class;
  }

  @Override
  public Result<SessionView> handle(ExtendSessionCommand c) {
    Result<UserSession> live = guard.live(c.sessionId());
    if (live.isFailure()) {
      return Result.failure(live.error());
    }
    SessionPolicy policy = kit.settings().session();
    UserSession session = live.value();
    session.touch(policy, kit.now());
    if (!kit.sessions().touchIfOpen(session)) {
      return Result.failure(IdentityAccessErrors.sessionExpired());
    }
    return Result.success(GetCurrentSessionHandler.view(kit, session, policy));
  }
}
