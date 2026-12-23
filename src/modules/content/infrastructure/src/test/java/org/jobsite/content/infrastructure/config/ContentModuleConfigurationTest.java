package org.jobsite.content.infrastructure.config;

import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.net.URI;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.springframework.core.env.StandardEnvironment;

/** Code review S-4: prod refuses a localhost public base URL. */
@Tag("BC-06")
class ContentModuleConfigurationTest {

  private static ContentProperties props(String url) {
    return new ContentProperties(URI.create(url), null, null, null, null, null, null);
  }

  private static StandardEnvironment env(String... profiles) {
    StandardEnvironment env = new StandardEnvironment();
    env.setActiveProfiles(profiles);
    return env;
  }

  @Test
  void prodWithLocalhostFailsFast() {
    for (String url :
        new String[] {"http://localhost:8080", "http://127.0.0.1", "http://[::1]:8080"}) {
      assertThatThrownBy(
              () -> ContentModuleConfiguration.requirePublicBaseUrl(props(url), env("prod")))
          .isInstanceOf(IllegalStateException.class);
    }
  }

  @Test
  void prodWithPublicUrlAndOtherProfilesWithLocalhostStart() {
    assertThatCode(() ->
            ContentModuleConfiguration.requirePublicBaseUrl(
                props("https://jobsite.example"), env("prod")))
        .doesNotThrowAnyException();
    assertThatCode(() ->
            ContentModuleConfiguration.requirePublicBaseUrl(
                props("http://localhost:8080"), env("local")))
        .doesNotThrowAnyException();
    assertThatCode(() ->
            ContentModuleConfiguration.requirePublicBaseUrl(props("http://localhost:8080"), env()))
        .doesNotThrowAnyException();
  }
}
