package org.jobsite.identityaccess.domain.model;

import java.time.Instant;

/**
 * OIDC tokens issued by the identity provider; the token texts are masked in {@code toString()}.
 *
 * @param accessToken the access token (JWT)
 * @param idToken the id token (JWT)
 * @param expiresAt expiry of the access token
 */
public record IssuedTokens(String accessToken, String idToken, Instant expiresAt) {

  @Override
  public String toString() {
    return "IssuedTokens[accessToken=***, idToken=***, expiresAt=" + expiresAt + "]";
  }
}
