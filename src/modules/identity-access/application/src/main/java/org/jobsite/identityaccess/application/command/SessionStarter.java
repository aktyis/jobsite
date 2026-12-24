package org.jobsite.identityaccess.application.command;

import java.util.Objects;
import org.jobsite.buildingblocks.domain.Result;
import org.jobsite.identityaccess.application.command.support.IdentityToolkit;
import org.jobsite.identityaccess.domain.model.AccessEventType;
import org.jobsite.identityaccess.domain.model.AccessOutcome;
import org.jobsite.identityaccess.domain.model.IssuedTokens;
import org.jobsite.identityaccess.domain.model.SessionId;
import org.jobsite.identityaccess.domain.model.UserAccount;
import org.jobsite.identityaccess.domain.model.UserSession;

/**
 * Issues tokens for a new session (AC-BC01-09): the IdP is called before anything is stored (trace
 * risk 12); then the session, the login success and {@code LOGIN_SUCCEEDED}.
 */
final class SessionStarter {

  private final IdentityToolkit kit;

  SessionStarter(IdentityToolkit kit) {
    this.kit = Objects.requireNonNull(kit, "kit");
  }

  Result<IssuedTokens> start(
      UserAccount account, boolean mfaVerified, String sourceIp, String userAgent) {
    SessionId generated = new SessionId(kit.ids().newUuid());
    Result<IssuedTokens> tokens =
        kit.idp().issueTokens(account.id(), generated, account.roles(), mfaVerified);
    if (tokens.isFailure()) {
      return tokens;
    }
    // a provider that fixes its own session id (Keycloak sid) wins, so the token matches the row
    SessionId sessionId =
        tokens.value().sessionId() != null ? tokens.value().sessionId() : generated;
    account.recordSuccessfulLogin(kit.now());
    kit.accounts().save(account);
    kit.sessions()
        .save(
            UserSession.start(
                sessionId, account.id(), mfaVerified, kit.settings().session(), kit.now()));
    kit.accessLog()
        .append(
            AccessEventType.LOGIN_SUCCEEDED,
            account.id(),
            null,
            sourceIp,
            userAgent,
            AccessOutcome.SUCCESS,
            null);
    return tokens;
  }
}
