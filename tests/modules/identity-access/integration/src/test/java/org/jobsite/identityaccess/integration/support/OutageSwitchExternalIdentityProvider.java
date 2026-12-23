package org.jobsite.identityaccess.integration.support;

import java.util.Objects;
import java.util.Set;
import java.util.function.Supplier;
import org.jobsite.buildingblocks.domain.Error;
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
 * Test-only {@code @Primary} wrapper of the real {@code LocalExternalIdentityProvider} (stub mode,
 * {@link TestPortsConfiguration}): delegates every call unchanged until a test switches it {@link
 * #down()}, then answers {@code IDENTITY_ACCESS_PROVIDER_UNAVAILABLE} (kind UNAVAILABLE) as an IdP
 * outage would (T-BC01-I14, AC-BC01-44). The context is shared: a test that switches it down must
 * switch it {@link #up()} again in a {@code finally} block.
 */
public final class OutageSwitchExternalIdentityProvider implements ExternalIdentityProvider {

  private final ExternalIdentityProvider delegate;
  private volatile boolean down;

  public OutageSwitchExternalIdentityProvider(ExternalIdentityProvider delegate) {
    this.delegate = Objects.requireNonNull(delegate, "delegate");
  }

  /** Every following call fails with PROVIDER_UNAVAILABLE. */
  public void down() {
    down = true;
  }

  /** Back to the real adapter. */
  public void up() {
    down = false;
  }

  private <T> Result<T> call(Supplier<Result<T>> real) {
    if (down) {
      return Result.failure(
          Error.unavailable(
              "IDENTITY_ACCESS_PROVIDER_UNAVAILABLE", "Identity provider unavailable."));
    }
    return real.get();
  }

  @Override
  public Result<Void> createUser(UserAccountId id, LoginIdentity identity, RawPassword password) {
    return call(() -> delegate.createUser(id, identity, password));
  }

  @Override
  public Result<Void> setPassword(UserAccountId id, RawPassword password) {
    return call(() -> delegate.setPassword(id, password));
  }

  @Override
  public Result<Void> verifyPassword(UserAccountId id, RawPassword password) {
    return call(() -> delegate.verifyPassword(id, password));
  }

  @Override
  public Result<IssuedTokens> issueTokens(
      UserAccountId id, SessionId sessionId, Set<Role> roles, boolean mfaVerified) {
    return call(() -> delegate.issueTokens(id, sessionId, roles, mfaVerified));
  }

  @Override
  public Result<MfaEnrollment> beginTotpEnrollment(UserAccountId id) {
    return call(() -> delegate.beginTotpEnrollment(id));
  }

  @Override
  public Result<Void> confirmTotpEnrollment(UserAccountId id, String code) {
    return call(() -> delegate.confirmTotpEnrollment(id, code));
  }

  @Override
  public Result<Void> verifyTotp(UserAccountId id, String code) {
    return call(() -> delegate.verifyTotp(id, code));
  }

  @Override
  public Result<Void> enableUser(UserAccountId id) {
    return call(() -> delegate.enableUser(id));
  }

  @Override
  public Result<Void> disableUser(UserAccountId id) {
    return call(() -> delegate.disableUser(id));
  }

  @Override
  public Result<Void> deleteUser(UserAccountId id) {
    return call(() -> delegate.deleteUser(id));
  }

  @Override
  public Result<Void> revokeSessions(UserAccountId id) {
    return call(() -> delegate.revokeSessions(id));
  }
}
