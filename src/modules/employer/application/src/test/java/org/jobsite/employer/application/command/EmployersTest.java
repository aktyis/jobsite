package org.jobsite.employer.application.command;

import static org.assertj.core.api.Assertions.assertThat;

import java.net.URI;
import org.jobsite.buildingblocks.domain.Result;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

/** The website is linked from the public profile: only http(s) with a host (audit T4). */
class EmployersTest {

  @Test
  void noWebsiteIsAllowed() {
    assertThat(Employers.checkWebsite(null).isSuccess()).isTrue();
  }

  @ParameterizedTest
  @ValueSource(strings = {"http://acme.test", "https://acme.test/about", "HTTPS://ACME.TEST"})
  void httpAndHttpsWithAHostAreAccepted(String url) {
    assertThat(Employers.checkWebsite(URI.create(url)).isSuccess()).isTrue();
  }

  @ParameterizedTest
  @ValueSource(
      strings = {
        "javascript://evil.test/%0Aalert(1)",
        "ftp://acme.test",
        "data://acme.test/x",
        "acme.test",
        "/relative/path",
        "https:///nohost",
        "mailto:o@acme.test"
      })
  void otherSchemesAndHostlessValuesAreRejected(String url) {
    Result<Void> r = Employers.checkWebsite(URI.create(url));

    assertThat(r.isFailure()).isTrue();
    assertThat(r.error().code()).isEqualTo("EMPLOYER_INVALID_URL");
  }
}
