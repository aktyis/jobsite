package org.jobsite.identityaccess.acceptance.support;

import java.time.Instant;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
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
 * Test double of the IdP port (package §5.1, §13.2 {@code FakeExternalIdentityProvider}): keeps
 * users, passwords and TOTP enrollment in memory and records what the module asked of it. Can be
 * switched to UNAVAILABLE ({@code IDENTITY_ACCESS_PROVIDER_UNAVAILABLE}) for every call. It stubs
 * return values only; tests read its state, never verify calls on internals (Foundations §10.4).
 */
public final class FakeExternalIdentityProvider implements ExternalIdentityProvider {

  /** The only TOTP code the fake accepts. */
  public static final String VALID_TOTP = "654321";

  /** Secret shown by {@link #beginTotpEnrollment}. */
  public static final String TOTP_SECRET = "FAKETOTPSECRETBASE32";

  /** One {@code issueTokens} call. */
  public record Issued(
      UserAccountId userAccountId, SessionId sessionId, Set<Role> roles, boolean mfaVerified) {}

  private static final class FakeUser {
    final LoginIdentity identity;
    String password;
    boolean disabled;
    boolean totpConfirmed;

    FakeUser(LoginIdentity identity, String password) {
      this.identity = identity;
      this.password = password;
    }
  }

  private final Map<UserAccountId, FakeUser> users = new LinkedHashMap<>();
  private final List<UserAccountId> deleted = new ArrayList<>();
  private final List<UserAccountId> sessionRevocations = new ArrayList<>();
  private final List<Issued> issued = new ArrayList<>();
  private final Map<UserAccountId, Integer> totpEnrollmentsBegun = new LinkedHashMap<>();
  private final java.util.Set<UserAccountId> totpCodeUsed = new java.util.HashSet<>();
  private int createUserCalls;
  private boolean unavailable;
  private boolean totpReplayGuard;

  /** Every following call fails with PROVIDER_UNAVAILABLE until switched back. */
  public synchronized void setUnavailable(boolean unavailable) {
    this.unavailable = unavailable;
  }

  /**
   * Models the last-step replay guard of the real adapters (INV-BC01-22): once on, {@link
   * #verifyTotp} accepts {@link #VALID_TOTP} only once per user; a second use is a replay and fails
   * {@code IDENTITY_ACCESS_MFA_CODE_INVALID}. Off by default, so the older tests may reuse the
   * code.
   */
  public synchronized void setTotpReplayGuard(boolean on) {
    this.totpReplayGuard = on;
    this.totpCodeUsed.clear();
  }

  /** How many pending TOTP secrets were created for {@code id} ({@link #beginTotpEnrollment}). */
  public synchronized int totpEnrollmentsBegun(UserAccountId id) {
    return totpEnrollmentsBegun.getOrDefault(id, 0);
  }

  /** Whether {@code id} has a confirmed TOTP factor. */
  public synchronized boolean isTotpConfirmed(UserAccountId id) {
    FakeUser user = users.get(id);
    return user != null && user.totpConfirmed;
  }

  public synchronized boolean hasUser(UserAccountId id) {
    return users.containsKey(id);
  }

  public synchronized int userCount() {
    return users.size();
  }

  public synchronized int createUserCalls() {
    return createUserCalls;
  }

  public synchronized boolean isDisabled(UserAccountId id) {
    FakeUser user = users.get(id);
    return user != null && user.disabled;
  }

  public synchronized LoginIdentity identityOf(UserAccountId id) {
    FakeUser user = users.get(id);
    return user == null ? null : user.identity;
  }

  public synchronized List<UserAccountId> deleted() {
    return List.copyOf(deleted);
  }

  public synchronized List<UserAccountId> sessionRevocations() {
    return List.copyOf(sessionRevocations);
  }

  public synchronized List<Issued> issued() {
    return List.copyOf(issued);
  }

  /** The last {@code issueTokens} call. */
  public synchronized Issued lastIssued() {
    if (issued.isEmpty()) {
      throw new AssertionError("no tokens were issued");
    }
    return issued.get(issued.size() - 1);
  }

  private static <T> Result<T> unavailableResult() {
    return Result.failure(
        Error.unavailable(
            "IDENTITY_ACCESS_PROVIDER_UNAVAILABLE", "Identity provider unavailable."));
  }

  private static <T> Result<T> invalidCredentials() {
    return Result.failure(
        Error.unauthenticated("IDENTITY_ACCESS_INVALID_CREDENTIALS", "Invalid credentials."));
  }

  private static <T> Result<T> invalidTotp() {
    return Result.failure(
        Error.unauthenticated("IDENTITY_ACCESS_MFA_CODE_INVALID", "Invalid MFA code."));
  }

  private static String text(RawPassword password) {
    return password == null || password.value() == null ? null : new String(password.value());
  }

  @Override
  public synchronized Result<Void> createUser(
      UserAccountId id, LoginIdentity identity, RawPassword password) {
    if (unavailable) {
      return unavailableResult();
    }
    createUserCalls++;
    users.put(id, new FakeUser(identity, text(password)));
    return Result.success();
  }

  @Override
  public synchronized Result<Void> setPassword(UserAccountId id, RawPassword password) {
    if (unavailable) {
      return unavailableResult();
    }
    FakeUser user = users.get(id);
    if (user != null) {
      user.password = text(password);
    }
    return Result.success();
  }

  @Override
  public synchronized Result<Void> verifyPassword(UserAccountId id, RawPassword password) {
    if (unavailable) {
      return unavailableResult();
    }
    FakeUser user = users.get(id);
    String given = text(password);
    if (user == null || user.password == null || !user.password.equals(given)) {
      return invalidCredentials();
    }
    return Result.success();
  }

  @Override
  public synchronized Result<IssuedTokens> issueTokens(
      UserAccountId id, SessionId sessionId, Set<Role> roles, boolean mfaVerified) {
    if (unavailable) {
      return unavailableResult();
    }
    issued.add(new Issued(id, sessionId, Set.copyOf(roles), mfaVerified));
    String sid = sessionId == null ? "none" : sessionId.value().toString();
    return Result.success(
        new IssuedTokens("access-" + sid, "id-" + sid, Instant.parse("2100-01-01T00:00:00Z")));
  }

  @Override
  public synchronized Result<MfaEnrollment> beginTotpEnrollment(UserAccountId id) {
    if (unavailable) {
      return unavailableResult();
    }
    totpEnrollmentsBegun.merge(id, 1, Integer::sum);
    return Result.success(
        new MfaEnrollment(
            "otpauth://totp/JobSite:" + id + "?secret=" + TOTP_SECRET + "&issuer=JobSite",
            TOTP_SECRET));
  }

  @Override
  public synchronized Result<Void> confirmTotpEnrollment(UserAccountId id, String code) {
    if (unavailable) {
      return unavailableResult();
    }
    FakeUser user = users.get(id);
    if (user == null || !VALID_TOTP.equals(code)) {
      return invalidTotp();
    }
    user.totpConfirmed = true;
    return Result.success();
  }

  @Override
  public synchronized Result<Void> verifyTotp(UserAccountId id, String code) {
    if (unavailable) {
      return unavailableResult();
    }
    FakeUser user = users.get(id);
    if (user == null || !user.totpConfirmed || !VALID_TOTP.equals(code)) {
      return invalidTotp();
    }
    if (totpReplayGuard && !totpCodeUsed.add(id)) {
      return invalidTotp();
    }
    return Result.success();
  }

  @Override
  public synchronized Result<Void> enableUser(UserAccountId id) {
    if (unavailable) {
      return unavailableResult();
    }
    FakeUser user = users.get(id);
    if (user != null) {
      user.disabled = false;
    }
    return Result.success();
  }

  @Override
  public synchronized Result<Void> disableUser(UserAccountId id) {
    if (unavailable) {
      return unavailableResult();
    }
    FakeUser user = users.get(id);
    if (user != null) {
      user.disabled = true;
    }
    return Result.success();
  }

  @Override
  public synchronized Result<Void> deleteUser(UserAccountId id) {
    if (unavailable) {
      return unavailableResult();
    }
    users.remove(id);
    deleted.add(id);
    return Result.success();
  }

  @Override
  public synchronized Result<Void> revokeSessions(UserAccountId id) {
    if (unavailable) {
      return unavailableResult();
    }
    sessionRevocations.add(id);
    return Result.success();
  }
}
