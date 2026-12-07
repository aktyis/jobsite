package org.jobsite.documentlanguage.infrastructure.adapter;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.time.Duration;
import java.time.Instant;
import java.util.UUID;
import org.jobsite.buildingblocks.domain.Result;
import org.jobsite.buildingblocks.sharedkernel.DocumentId;
import org.jobsite.documentlanguage.domain.model.DocumentLanguageErrors;
import org.jobsite.documentlanguage.domain.model.SignedUrl;
import org.jobsite.documentlanguage.domain.model.StorageKey;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;

@Tag("BC-03")
class HmacSignedUrlIssuerTest {

  private static final Instant T0 = Instant.parse("2026-12-03T10:00:00Z");
  private static final UUID OWNER = UUID.fromString("00000000-0000-4000-a000-000000000001");
  private static final DocumentId ID =
      new DocumentId(UUID.fromString("00000000-0000-4000-a000-000000000002"));
  private static final StorageKey KEY = new StorageKey("JOB_SEEKER/" + OWNER + "/" + ID.value());

  private final HmacSignedUrlIssuer issuer =
      new HmacSignedUrlIssuer("unit-test-secret-0123456789", "https://jobsite.test/");

  private static String token(SignedUrl url) {
    return url.url().getRawPath().substring(HmacSignedUrlIssuer.PATH.length());
  }

  @Test
  @DisplayName(
      "issued URL: base + /api/v1/document-contents/{token}; no owner id; expiry = now + ttl")
  void issue() {
    SignedUrl url = issuer.issue(KEY, ID, Duration.ofMinutes(5), T0);

    assertThat(url.url().toString()).startsWith("https://jobsite.test/api/v1/document-contents/");
    assertThat(url.url().toString()).doesNotContain(OWNER.toString());
    assertThat(url.expiresAt()).isEqualTo(T0.plus(Duration.ofMinutes(5)));
    assertThat(issuer.verify(token(url), T0.plusSeconds(299)).value()).isEqualTo(ID);
  }

  @Test
  @DisplayName("T-BC03-U08 a token verified at or after expiry is SIGNED_URL_EXPIRED")
  void expired() {
    String token = token(issuer.issue(KEY, ID, Duration.ofMinutes(5), T0));

    Result<DocumentId> r = issuer.verify(token, T0.plus(Duration.ofMinutes(5)));

    assertThat(r.error().code()).isEqualTo(DocumentLanguageErrors.SIGNED_URL_EXPIRED);
  }

  @Test
  @DisplayName("T-BC03-U08 a token with an altered documentId (or any byte) is SIGNED_URL_INVALID")
  void altered() {
    String token = token(issuer.issue(KEY, ID, Duration.ofMinutes(5), T0));
    char[] c = token.toCharArray();
    c[3] = c[3] == 'A' ? 'B' : 'A';

    assertThat(issuer.verify(new String(c), T0).error().code())
        .isEqualTo(DocumentLanguageErrors.SIGNED_URL_INVALID);
    assertThat(issuer.verify("not-a-token", T0).error().code())
        .isEqualTo(DocumentLanguageErrors.SIGNED_URL_INVALID);
    assertThat(issuer.verify("%%%", T0).error().code())
        .isEqualTo(DocumentLanguageErrors.SIGNED_URL_INVALID);
  }

  @Test
  @DisplayName("S5(b): extending the expiry bytes breaks the MAC (INVALID, not a longer link)")
  void alteredExpiry() {
    String token = token(issuer.issue(KEY, ID, Duration.ofMinutes(5), T0));
    byte[] raw = java.util.Base64.getUrlDecoder().decode(token);
    raw[20] ^= 0x01; // inside expiresAtMillis (bytes 16..23)
    String tampered = java.util.Base64.getUrlEncoder().withoutPadding().encodeToString(raw);

    assertThat(tampered).hasSize(HmacSignedUrlIssuer.TOKEN_LENGTH);
    assertThat(issuer.verify(tampered, T0.plus(Duration.ofHours(1))).error().code())
        .isEqualTo(DocumentLanguageErrors.SIGNED_URL_INVALID);
  }

  @Test
  @DisplayName("S5(b)/N-3: tokens of the wrong length or null are INVALID before decoding")
  void wrongLength() {
    String token = token(issuer.issue(KEY, ID, Duration.ofMinutes(5), T0));

    assertThat(token).hasSize(HmacSignedUrlIssuer.TOKEN_LENGTH);
    assertThat(issuer.verify(token + "A", T0).error().code())
        .isEqualTo(DocumentLanguageErrors.SIGNED_URL_INVALID);
    assertThat(issuer.verify(token.substring(1), T0).error().code())
        .isEqualTo(DocumentLanguageErrors.SIGNED_URL_INVALID);
    assertThat(issuer.verify(null, T0).error().code())
        .isEqualTo(DocumentLanguageErrors.SIGNED_URL_INVALID);
    // right length, not base64url
    assertThat(issuer.verify("%".repeat(HmacSignedUrlIssuer.TOKEN_LENGTH), T0).error().code())
        .isEqualTo(DocumentLanguageErrors.SIGNED_URL_INVALID);
  }

  @Test
  @DisplayName(
      "a token signed with another secret is SIGNED_URL_INVALID; a short secret is refused")
  void otherSecret() {
    String token =
        token(
            new HmacSignedUrlIssuer("another-secret-0123456789", "https://x")
                .issue(KEY, ID, Duration.ofMinutes(5), T0));

    assertThat(issuer.verify(token, T0).error().code())
        .isEqualTo(DocumentLanguageErrors.SIGNED_URL_INVALID);
    assertThatThrownBy(() -> new HmacSignedUrlIssuer("short", "https://x"))
        .isInstanceOf(IllegalStateException.class);
    assertThatThrownBy(() -> new HmacSignedUrlIssuer(null, "https://x"))
        .isInstanceOf(IllegalStateException.class);
  }
}
