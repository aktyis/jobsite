package org.jobsite.identityaccess.domain.port;

import java.util.Set;
import org.jobsite.buildingblocks.domain.Result;
import org.jobsite.buildingblocks.sharedkernel.Role;
import org.jobsite.buildingblocks.sharedkernel.UserAccountId;
import org.jobsite.identityaccess.domain.model.IssuedTokens;
import org.jobsite.identityaccess.domain.model.LoginIdentity;
import org.jobsite.identityaccess.domain.model.MfaEnrollment;
import org.jobsite.identityaccess.domain.model.RawPassword;
import org.jobsite.identityaccess.domain.model.SessionId;

/**
 * Outbound ACL to the identity product (package §5.1): credentials, tokens, TOTP. Failures are
 * {@code IDENTITY_ACCESS_INVALID_CREDENTIALS}, {@code IDENTITY_ACCESS_MFA_CODE_INVALID} or {@code
 * IDENTITY_ACCESS_PROVIDER_UNAVAILABLE}.
 */
public interface ExternalIdentityProvider {

  /** Creates the user; {@code password} is {@code null} for STAFF (set later by reset code). */
  Result<Void> createUser(UserAccountId id, LoginIdentity identity, RawPassword password);

  Result<Void> setPassword(UserAccountId id, RawPassword password);

  /** {@code IDENTITY_ACCESS_INVALID_CREDENTIALS} for a wrong or missing password. */
  Result<Void> verifyPassword(UserAccountId id, RawPassword password);

  /**
   * OIDC tokens with {@code sub = id}; {@code sid} equals the id of the BC-01 {@code UserSession}:
   * the provider's own sid when it fixes one itself (Keycloak, returned in {@code
   * IssuedTokens.sessionId}), else the given {@code sessionId}; {@code amr} has mfa if verified.
   */
  Result<IssuedTokens> issueTokens(
      UserAccountId id, SessionId sessionId, Set<Role> roles, boolean mfaVerified);

  Result<MfaEnrollment> beginTotpEnrollment(UserAccountId id);

  Result<Void> confirmTotpEnrollment(UserAccountId id, String code);

  Result<Void> verifyTotp(UserAccountId id, String code);

  Result<Void> enableUser(UserAccountId id);

  Result<Void> disableUser(UserAccountId id);

  /** Idempotent: an unknown user is a success. */
  Result<Void> deleteUser(UserAccountId id);

  Result<Void> revokeSessions(UserAccountId id);
}
