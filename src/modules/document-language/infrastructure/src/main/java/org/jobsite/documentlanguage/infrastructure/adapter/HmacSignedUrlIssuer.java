package org.jobsite.documentlanguage.infrastructure.adapter;

import java.net.URI;
import java.nio.ByteBuffer;
import java.nio.charset.StandardCharsets;
import java.security.GeneralSecurityException;
import java.security.MessageDigest;
import java.time.Duration;
import java.time.Instant;
import java.util.Arrays;
import java.util.Base64;
import java.util.UUID;
import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;
import org.jobsite.buildingblocks.domain.Result;
import org.jobsite.buildingblocks.sharedkernel.DocumentId;
import org.jobsite.documentlanguage.domain.model.DocumentLanguageErrors;
import org.jobsite.documentlanguage.domain.model.SignedUrl;
import org.jobsite.documentlanguage.domain.model.StorageKey;
import org.jobsite.documentlanguage.domain.port.SignedUrlIssuer;

/**
 * Local signed URLs (package §5.1, §12): {@code
 * ${public-base-url}/api/v1/document-contents/{token}} where the token is base64url(documentId[16]
 * | expiresAtMillis[8] | HMAC-SHA256[32]). It binds the document id only: neither file name nor
 * owner id appear (trace note N-2).
 */
public class HmacSignedUrlIssuer implements SignedUrlIssuer {

  public static final String PATH = "/api/v1/document-contents/";

  private static final String ALGORITHM = "HmacSHA256";
  private static final int PAYLOAD = 16 + 8;
  private static final int MAC = 32;
  private static final int MIN_SECRET_BYTES = 16;

  /** base64url without padding of 56 bytes. */
  static final int TOKEN_LENGTH = 75;

  private final SecretKeySpec key;
  private final String baseUrl;

  public HmacSignedUrlIssuer(String secret, String publicBaseUrl) {
    if (secret == null || secret.getBytes(StandardCharsets.UTF_8).length < MIN_SECRET_BYTES) {
      throw new IllegalStateException(
          "jobsite.document-language.signed-url.hmac-secret must be set (at least "
              + MIN_SECRET_BYTES
              + " bytes) when jobsite.adapters.blob-storage=filesystem");
    }
    this.key = new SecretKeySpec(secret.getBytes(StandardCharsets.UTF_8), ALGORITHM);
    this.baseUrl = AppPublicUrlBuilder.trimBase(publicBaseUrl);
  }

  @Override
  public SignedUrl issue(StorageKey storageKey, DocumentId id, Duration ttl, Instant now) {
    Instant expiresAt = now.plus(ttl);
    ByteBuffer buf = ByteBuffer.allocate(PAYLOAD + MAC);
    buf.putLong(id.value().getMostSignificantBits())
        .putLong(id.value().getLeastSignificantBits())
        .putLong(expiresAt.toEpochMilli());
    byte[] payload = Arrays.copyOf(buf.array(), PAYLOAD);
    buf.put(mac(payload));
    String token = Base64.getUrlEncoder().withoutPadding().encodeToString(buf.array());
    return new SignedUrl(URI.create(baseUrl + PATH + token), expiresAt);
  }

  @Override
  public Result<DocumentId> verify(String token, Instant now) {
    if (token == null || token.length() != TOKEN_LENGTH) {
      return Result.failure(DocumentLanguageErrors.signedUrlInvalid());
    }
    byte[] raw;
    try {
      raw = Base64.getUrlDecoder().decode(token);
    } catch (IllegalArgumentException e) {
      return Result.failure(DocumentLanguageErrors.signedUrlInvalid());
    }
    if (raw.length != PAYLOAD + MAC) {
      return Result.failure(DocumentLanguageErrors.signedUrlInvalid());
    }
    byte[] payload = Arrays.copyOf(raw, PAYLOAD);
    byte[] mac = Arrays.copyOfRange(raw, PAYLOAD, raw.length);
    if (!MessageDigest.isEqual(mac, mac(payload))) {
      return Result.failure(DocumentLanguageErrors.signedUrlInvalid());
    }
    ByteBuffer buf = ByteBuffer.wrap(payload);
    UUID id = new UUID(buf.getLong(), buf.getLong());
    long expiresAtMillis = buf.getLong();
    if (now.toEpochMilli() >= expiresAtMillis) {
      return Result.failure(DocumentLanguageErrors.signedUrlExpired());
    }
    return Result.success(new DocumentId(id));
  }

  private byte[] mac(byte[] payload) {
    try {
      Mac mac = Mac.getInstance(ALGORITHM);
      mac.init(key);
      return mac.doFinal(payload);
    } catch (GeneralSecurityException e) {
      throw new IllegalStateException("HmacSHA256 unavailable", e);
    }
  }
}
