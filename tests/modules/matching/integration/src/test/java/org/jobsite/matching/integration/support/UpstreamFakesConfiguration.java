package org.jobsite.matching.integration.support;

import java.time.Instant;
import java.time.temporal.ChronoUnit;
import org.jobsite.buildingblocks.testing.MutableClock;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Primary;

/**
 * Test beans of the BC-11 integration context (slice plan rule 18): fakes of the upstream {@code
 * contracts.api} BC-09 {@code MatchingProfileReader}, BC-05 {@code EmployerMembershipReader} and
 * BC-02 {@code TaxonomyReader}, and a {@code @Primary} {@link MutableClock} at the real current
 * time (so that rows written now and tokens issued now stay consistent).
 */
@TestConfiguration(proxyBeanMethods = false)
public class UpstreamFakesConfiguration {

  @Bean
  @Primary
  MutableClock testClock() {
    return new MutableClock(Instant.now().truncatedTo(ChronoUnit.MILLIS));
  }

  @Bean
  FakeUpstreamMatchingProfileReader fakeUpstreamMatchingProfileReader() {
    return new FakeUpstreamMatchingProfileReader();
  }

  @Bean
  FakeUpstreamMembershipReader fakeUpstreamMembershipReader() {
    return new FakeUpstreamMembershipReader();
  }

  @Bean
  FakeUpstreamTaxonomyReader fakeUpstreamTaxonomyReader() {
    return new FakeUpstreamTaxonomyReader();
  }
}
