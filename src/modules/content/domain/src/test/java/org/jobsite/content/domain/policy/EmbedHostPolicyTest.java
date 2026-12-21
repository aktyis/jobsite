package org.jobsite.content.domain.policy;

import static org.assertj.core.api.Assertions.assertThat;

import java.net.URI;
import java.util.Set;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

@Tag("BC-06")
class EmbedHostPolicyTest {

  private final EmbedHostPolicy policy =
      new EmbedHostPolicy(Set.of("www.youtube.com", " WWW.YouTube-NoCookie.com "));

  @ParameterizedTest
  @ValueSource(
      strings = {
        "https://www.youtube.com/embed/abc",
        "https://WWW.YOUTUBE.COM/embed/abc",
        "https://www.youtube.com:443/embed/abc",
        "https://www.youtube-nocookie.com/embed/abc",
        "  https://www.youtube.com/embed/abc  "
      })
  void allowsHttpsOnExactAllowListedHost(String url) {
    assertThat(policy.allows(url)).isTrue();
  }

  @ParameterizedTest
  @ValueSource(
      strings = {
        "http://www.youtube.com/embed/abc",
        "https://youtube.com/embed/abc",
        "https://www.youtube.com.evil.example/embed/abc",
        "https://evilwww.youtube.com/embed/abc",
        "https://m.www.youtube.com/embed/abc",
        "https://evil.example/?u=https://www.youtube.com/",
        "https://www.youtube.com@evil.example/embed",
        "https://user@www.youtube.com/embed/abc",
        "https://www.youtube.com:8443/embed/abc",
        "javascript:alert(1)",
        "//www.youtube.com/embed/abc",
        "/embed/abc",
        "https://www.you tube.com/x",
        "",
        "   "
      })
  void rejectsEverythingElse(String url) {
    assertThat(policy.allows(url)).isFalse();
  }

  @Test
  void rejectsNullAndOpaqueUris() {
    assertThat(policy.allows((String) null)).isFalse();
    assertThat(policy.allows((URI) null)).isFalse();
    assertThat(policy.allows(URI.create("mailto:a@www.youtube.com"))).isFalse();
  }

  @Test
  void emptyOrNullAllowListAllowsNothing() {
    assertThat(new EmbedHostPolicy(null).allows("https://www.youtube.com/embed/a")).isFalse();
    assertThat(new EmbedHostPolicy(Set.of()).allows("https://www.youtube.com/embed/a")).isFalse();
  }
}
