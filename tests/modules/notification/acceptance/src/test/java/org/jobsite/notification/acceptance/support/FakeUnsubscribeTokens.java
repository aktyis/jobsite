package org.jobsite.notification.acceptance.support;

import java.util.Optional;
import java.util.UUID;
import org.jobsite.buildingblocks.sharedkernel.UserAccountId;
import org.jobsite.notification.domain.model.NotificationType;
import org.jobsite.notification.domain.model.UnsubscribeClaim;
import org.jobsite.notification.domain.port.UnsubscribeTokens;

/**
 * Port fake for the HMAC token service: the token is the readable text {@code
 * tok:<userAccountId>:<TYPE>} (never valid otherwise), the link is {@code URL_PREFIX + token}.
 */
public final class FakeUnsubscribeTokens implements UnsubscribeTokens {

  public static final String URL_PREFIX = "https://jobsite.test/unsubscribe?token=";

  @Override
  public String issue(UserAccountId user, NotificationType type) {
    return "tok:" + user + ":" + type.name();
  }

  @Override
  public Optional<UnsubscribeClaim> verify(String token) {
    if (token == null || !token.startsWith("tok:")) {
      return Optional.empty();
    }
    String[] parts = token.split(":", -1);
    if (parts.length != 3) {
      return Optional.empty();
    }
    try {
      return Optional.of(
          new UnsubscribeClaim(
              new UserAccountId(UUID.fromString(parts[1])), NotificationType.valueOf(parts[2])));
    } catch (IllegalArgumentException e) {
      return Optional.empty();
    }
  }

  @Override
  public String urlFor(String token) {
    return URL_PREFIX + token;
  }

  /** The prefix every link issued for the user starts with (the type part is not pinned). */
  public static String linkPrefixOf(UserAccountId user) {
    return URL_PREFIX + "tok:" + user + ":";
  }
}
