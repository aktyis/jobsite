package org.jobsite.identityaccess.acceptance.support;

import java.util.ArrayDeque;
import java.util.Deque;
import java.util.Objects;
import java.util.Set;
import org.jobsite.buildingblocks.domain.Result;
import org.jobsite.buildingblocks.sharedkernel.Role;
import org.jobsite.buildingblocks.sharedkernel.UserAccountId;
import org.jobsite.identityaccess.domain.model.IssuedTokens;
import org.jobsite.identityaccess.domain.model.LoginIdentity;
import org.jobsite.identityaccess.domain.model.MfaEnrollment;
import org.jobsite.identityaccess.domain.model.RawPassword;
import org.jobsite.identityaccess.domain.model.SessionId;
import org.jobsite.identityaccess.domain.port.ExternalIdentityProvider;

/**
 * Models a provider that decides the session id itself (the Keycloak adapter, P3-PH5-C): wraps the
 * {@link FakeExternalIdentityProvider} and, while an override is queued, returns tokens whose
 * {@code sessionId} is that id (and whose token text carries it, like the fake does for the id it
 * is given). With no override queued it returns the wrapped fake's tokens unchanged (3-argument
 * shape, {@code sessionId == null}), like the Local adapter.
 *
 * <p>This is the only acceptance support file that needs the 4-argument {@code IssuedTokens}.
 */
public final class SessionOverridingIdentityProvider implements ExternalIdentityProvider {

  private final FakeExternalIdentityProvider delegate;
  private final Deque<SessionId> overrides = new ArrayDeque<>();

  public SessionOverridingIdentityProvider(FakeExternalIdentityProvider delegate) {
    this.delegate = Objects.requireNonNull(delegate, "delegate");
  }

  /** The next {@code issueTokens} call answers with this session id (one-shot, FIFO). */
  public synchronized void overrideNext(SessionId sessionId) {
    overrides.addLast(Objects.requireNonNull(sessionId, "sessionId"));
  }

  @Override
  public synchronized Result<IssuedTokens> issueTokens(
      UserAccountId id, SessionId sessionId, Set<Role> roles, boolean mfaVerified) {
    Result<IssuedTokens> issued = delegate.issueTokens(id, sessionId, roles, mfaVerified);
    if (issued.isFailure() || overrides.isEmpty()) {
      return issued;
    }
    SessionId chosen = overrides.removeFirst();
    IssuedTokens base = issued.value();
    return Result.success(
        new IssuedTokens("access-" + chosen, "id-" + chosen, base.expiresAt(), chosen));
  }

  @Override
  public Result<Void> createUser(UserAccountId id, LoginIdentity identity, RawPassword password) {
    return delegate.createUser(id, identity, password);
  }

  @Override
  public Result<Void> setPassword(UserAccountId id, RawPassword password) {
    return delegate.setPassword(id, password);
  }

  @Override
  public Result<Void> verifyPassword(UserAccountId id, RawPassword password) {
    return delegate.verifyPassword(id, password);
  }

  @Override
  public Result<MfaEnrollment> beginTotpEnrollment(UserAccountId id) {
    return delegate.beginTotpEnrollment(id);
  }

  @Override
  public Result<Void> confirmTotpEnrollment(UserAccountId id, String code) {
    return delegate.confirmTotpEnrollment(id, code);
  }

  @Override
  public Result<Void> verifyTotp(UserAccountId id, String code) {
    return delegate.verifyTotp(id, code);
  }

  @Override
  public Result<Void> enableUser(UserAccountId id) {
    return delegate.enableUser(id);
  }

  @Override
  public Result<Void> disableUser(UserAccountId id) {
    return delegate.disableUser(id);
  }

  @Override
  public Result<Void> deleteUser(UserAccountId id) {
    return delegate.deleteUser(id);
  }

  @Override
  public Result<Void> revokeSessions(UserAccountId id) {
    return delegate.revokeSessions(id);
  }
}
