package org.jobsite.notification.infrastructure.adapter;

import java.nio.charset.StandardCharsets;
import java.security.GeneralSecurityException;
import java.security.MessageDigest;
import java.util.Base64;
import java.util.Objects;
import java.util.Optional;
import java.util.UUID;
import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;
import org.jobsite.buildingblocks.sharedkernel.UserAccountId;
import org.jobsite.notification.domain.model.NotificationType;
import org.jobsite.notification.domain.model.UnsubscribeClaim;
import org.jobsite.notification.domain.port.UnsubscribeTokens;

/**
 * Signed unsubscribe tokens: {@code base64url(userId:TYPE) "." base64url(HMAC-SHA256)}. A token
 * never expires (the link in an old digest must keep working) and carries no contact data.
 */
public final class HmacUnsubscribeTokens implements UnsubscribeTokens {

  private static final String ALGORITHM = "HmacSHA256";
  private static final Base64.Encoder ENCODER = Base64.getUrlEncoder().withoutPadding();
  private static final Base64.Decoder DECODER = Base64.getUrlDecoder();

  private final byte[] secret;
  private final String baseUrl;

  public HmacUnsubscribeTokens(String secret, String baseUrl) {
    Objects.requireNonNull(secret, "secret");
    if (secret.isBlank()) {
      throw new IllegalArgumentException("the unsubscribe secret must not be blank");
    }
    this.secret = secret.getBytes(StandardCharsets.UTF_8);
    this.baseUrl = Objects.requireNonNull(baseUrl, "baseUrl").replaceAll("/+$", "");
  }

  @Override
  public String issue(UserAccountId user, NotificationType type) {
    String payload =
        ENCODER.encodeToString((user.value() + ":" + type.name()).getBytes(StandardCharsets.UTF_8));
    return payload + "." + ENCODER.encodeToString(mac(payload));
  }

  @Override
  public Optional<UnsubscribeClaim> verify(String token) {
    if (token == null) {
      return Optional.empty();
    }
    int dot = token.indexOf('.');
    if (dot < 1 || dot == token.length() - 1 || token.indexOf('.', dot + 1) >= 0) {
      return Optional.empty();
    }
    String payload = token.substring(0, dot);
    try {
      byte[] given = DECODER.decode(token.substring(dot + 1));
      if (!MessageDigest.isEqual(given, mac(payload))) {
        return Optional.empty();
      }
      String[] parts = new String(DECODER.decode(payload), StandardCharsets.UTF_8).split(":", -1);
      if (parts.length != 2) {
        return Optional.empty();
      }
      return Optional.of(
          new UnsubscribeClaim(
              new UserAccountId(UUID.fromString(parts[0])), NotificationType.valueOf(parts[1])));
    } catch (IllegalArgumentException e) {
      return Optional.empty();
    }
  }

  @Override
  public String urlFor(String token) {
    return baseUrl + "/unsubscribe?token=" + token;
  }

  private byte[] mac(String payload) {
    try {
      Mac mac = Mac.getInstance(ALGORITHM);
      mac.init(new SecretKeySpec(secret, ALGORITHM));
      return mac.doFinal(payload.getBytes(StandardCharsets.UTF_8));
    } catch (GeneralSecurityException e) {
      throw new IllegalStateException("HMAC is not available", e);
    }
  }
}
