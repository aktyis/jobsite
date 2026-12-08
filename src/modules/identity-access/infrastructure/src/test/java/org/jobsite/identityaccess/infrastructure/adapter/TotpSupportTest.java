package org.jobsite.identityaccess.infrastructure.adapter;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.time.ZoneOffset;
import org.jobsite.buildingblocks.testing.MutableClock;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

/** S10: RFC 6238 vectors, base32, the one-step window, AES-GCM round trip. */
@Tag("BC-01")
class TotpSupportTest {

  private static final byte[] RFC_KEY = "12345678901234567890".getBytes(StandardCharsets.US_ASCII);

  @ParameterizedTest(name = "T={0} -> {1}")
  @DisplayName("RFC 6238 appendix B SHA-1 vectors (last 6 digits)")
  @CsvSource({
    "59, 287082",
    "1111111109, 081804",
    "1111111111, 050471",
    "1234567890, 005924",
    "2000000000, 279037",
    "20000000000, 353130"
  })
  void rfcVectors(long epochSeconds, String expected) {
    assertThat(TotpSupport.code(RFC_KEY, epochSeconds / 30)).isEqualTo(expected);
  }

  @Test
  @DisplayName("base32 round trip, case-insensitive, ignores padding")
  void base32RoundTrip() {
    String encoded = TotpSupport.base32(RFC_KEY);
    assertThat(encoded).isEqualTo("GEZDGNBVGY3TQOJQGEZDGNBVGY3TQOJQ");
    assertThat(TotpSupport.unbase32(encoded)).isEqualTo(RFC_KEY);
    assertThat(TotpSupport.unbase32(encoded.toLowerCase(java.util.Locale.ROOT) + "====="))
        .isEqualTo(RFC_KEY);
  }

  @Test
  @DisplayName(
      "a code matches its own step and one step either side, not two; the step is reported")
  void window() {
    MutableClock clock = new MutableClock(Instant.ofEpochSecond(1_111_111_111L));
    TotpSupport totp = new TotpSupport(clock.withZone(ZoneOffset.UTC), "module-secret");
    String secret = TotpSupport.base32(RFC_KEY);
    long step = 1_111_111_111L / 30;

    assertThat(totp.matchingStep(secret, "050471")).isEqualTo(step);
    assertThat(totp.matches(secret, TotpSupport.code(RFC_KEY, step - 1))).isTrue();
    assertThat(totp.matchingStep(secret, TotpSupport.code(RFC_KEY, step + 1))).isEqualTo(step + 1);
    assertThat(totp.matches(secret, TotpSupport.code(RFC_KEY, step + 2))).isFalse();
    assertThat(totp.matches(secret, TotpSupport.code(RFC_KEY, step - 2))).isFalse();
    assertThat(totp.matchingStep(secret, "12345")).isEqualTo(-1);
    assertThat(totp.matchingStep(secret, null)).isEqualTo(-1);
    assertThat(totp.matchingStep(null, "050471")).isEqualTo(-1);
  }

  @Test
  @DisplayName("AES-GCM: round trip, random IV, another module secret cannot decrypt")
  void encryption() {
    MutableClock clock = new MutableClock(Instant.EPOCH);
    TotpSupport a = new TotpSupport(clock, "secret-a");
    TotpSupport b = new TotpSupport(clock, "secret-b");
    String secret = a.newSecret();

    String first = a.encrypt(secret);
    assertThat(a.decrypt(first)).isEqualTo(secret);
    assertThat(a.encrypt(secret)).isNotEqualTo(first);
    assertThat(secret).hasSize(32).matches("[A-Z2-7]+");
    assertThatThrownBy(() -> b.decrypt(first)).isInstanceOf(IllegalStateException.class);
  }

  @Test
  @DisplayName("the otpauth URI names issuer, algorithm, digits and period")
  void uri() {
    String uri =
        TotpSupport.uri(
            new org.jobsite.buildingblocks.sharedkernel.UserAccountId(
                java.util.UUID.fromString("00000000-0000-4000-a000-000000000001")),
            "ABC");
    assertThat(uri)
        .startsWith("otpauth://totp/JobSite%3A00000000-0000-4000-a000-000000000001?secret=ABC")
        .endsWith("&issuer=JobSite&algorithm=SHA1&digits=6&period=30");
  }
}
