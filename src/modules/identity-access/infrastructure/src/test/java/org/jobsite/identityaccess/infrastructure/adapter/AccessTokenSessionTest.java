package org.jobsite.identityaccess.infrastructure.adapter;

import static org.assertj.core.api.Assertions.assertThat;

import java.nio.charset.StandardCharsets;
import java.util.Base64;
import java.util.UUID;
import org.junit.jupiter.api.Test;

class AccessTokenSessionTest {

  private static final UUID SID = UUID.fromString("5eed0000-0000-4000-8000-00000000c001");

  private static String jwt(String payload) {
    Base64.Encoder enc = Base64.getUrlEncoder().withoutPadding();
    return enc.encodeToString("{\"alg\":\"RS256\"}".getBytes(StandardCharsets.UTF_8))
        + "."
        + enc.encodeToString(payload.getBytes(StandardCharsets.UTF_8))
        + ".c2ln";
  }

  @Test
  void readsUuidSid() {
    assertThat(AccessTokenSession.sessionIdOf(jwt("{\"sid\":\"" + SID + "\"}")).value())
        .isEqualTo(SID);
  }

  @Test
  void everythingElseIsNull() {
    assertThat(AccessTokenSession.sessionIdOf(jwt("{}"))).isNull();
    assertThat(AccessTokenSession.sessionIdOf(jwt("{\"sid\":7}"))).isNull();
    assertThat(AccessTokenSession.sessionIdOf(jwt("{\"sid\":\"x\"}"))).isNull();
    assertThat(AccessTokenSession.sessionIdOf("opaque")).isNull();
    assertThat(AccessTokenSession.sessionIdOf(null)).isNull();
  }
}
