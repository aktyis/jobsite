package org.jobsite.identityaccess.acceptance;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.Instant;
import java.util.UUID;
import org.jobsite.identityaccess.domain.model.IssuedTokens;
import org.jobsite.identityaccess.domain.model.SessionId;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;

/** P3-PH5-C: the optional provider session id on {@link IssuedTokens} (T-BC01-C11, C12). */
@Tag("BC-01")
class IssuedTokensTest {

  private static final Instant EXPIRES = Instant.parse("2100-01-01T00:00:00Z");
  private static final SessionId SID =
      new SessionId(UUID.fromString("5eed0000-0000-4000-8000-00000000c001"));

  @Test
  @DisplayName(
      "T-BC01-C11 the 3-argument constructor keeps the old shape and leaves sessionId null")
  void threeArgumentConstructorHasNoSessionId() {
    IssuedTokens tokens = new IssuedTokens("access-secret", "id-secret", EXPIRES);

    assertThat(tokens.accessToken()).isEqualTo("access-secret");
    assertThat(tokens.idToken()).isEqualTo("id-secret");
    assertThat(tokens.expiresAt()).isEqualTo(EXPIRES);
    assertThat(tokens.sessionId()).isNull();
    assertThat(tokens).isEqualTo(new IssuedTokens("access-secret", "id-secret", EXPIRES, null));
  }

  @Test
  @DisplayName(
      "T-BC01-C12 the 4-argument constructor carries the session id; toString masks both tokens and shows no token text")
  void toStringMasksTokens() {
    IssuedTokens tokens = new IssuedTokens("access-secret", "id-secret", EXPIRES, SID);

    assertThat(tokens.sessionId()).isEqualTo(SID);
    assertThat(tokens.toString()).doesNotContain("access-secret").doesNotContain("id-secret");
    assertThat(tokens.toString()).contains("accessToken=***").contains("idToken=***");
    assertThat(new IssuedTokens("access-secret", "id-secret", EXPIRES).toString())
        .doesNotContain("access-secret")
        .doesNotContain("id-secret");
  }
}
