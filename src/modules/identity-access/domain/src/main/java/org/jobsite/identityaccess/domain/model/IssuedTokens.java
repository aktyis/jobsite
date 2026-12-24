package org.jobsite.identityaccess.domain.model;

import java.time.Instant;

/**
 * OIDC tokens issued by the identity provider; the token texts are masked in {@code toString()}.
 *
 * @param accessToken the access token (JWT)
 * @param idToken the id token (JWT)
 * @param expiresAt expiry of the access token
 * @param sessionId the session id the provider put in the tokens ({@code sid}); null when unknown
 */
public record IssuedTokens(
    String accessToken, String idToken, Instant expiresAt, SessionId sessionId) {

  public IssuedTokens(String accessToken, String idToken, Instant expiresAt) {
    this(accessToken, idToken, expiresAt, null);
  }

  @Override
  public String toString() {
    return "IssuedTokens[accessToken=***, idToken=***, expiresAt=" + expiresAt + "]";
  }
}
