package org.jobsite.identityaccess.infrastructure.adapter;

import com.nimbusds.jwt.JWTParser;
import java.util.UUID;
import org.jobsite.identityaccess.domain.model.SessionId;

/**
 * Reads the {@code sid} claim of an access token that came straight from Keycloak over the back
 * channel (no signature check needed). Never throws, never logs token text.
 */
final class AccessTokenSession {

  private AccessTokenSession() {}

  /** The session id in the token, or null when absent, not a UUID string, or unreadable. */
  static SessionId sessionIdOf(String accessToken) {
    try {
      Object sid = JWTParser.parse(accessToken).getJWTClaimsSet().getClaim("sid");
      return sid instanceof String text ? new SessionId(UUID.fromString(text)) : null;
    } catch (Exception e) {
      return null;
    }
  }
}
