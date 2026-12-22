package org.jobsite.jobposting.integration.support;

import java.time.Instant;
import java.time.temporal.ChronoUnit;
import org.jobsite.buildingblocks.testing.MutableClock;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Primary;

/**
 * Test beans of the BC-07 integration context: fakes of the upstream contracts BC-07 calls (BC-05
 * {@code EmployerMembershipReader} and {@code EmployerPublicProfileReader}, BC-02 {@code
 * TaxonomyReader}; plan rule 13) and a {@code @Primary} {@link MutableClock} at the real current
 * time.
 */
@TestConfiguration(proxyBeanMethods = false)
public class UpstreamFakesConfiguration {

  @Bean
  @Primary
  MutableClock testClock() {
    return new MutableClock(Instant.now().truncatedTo(ChronoUnit.MILLIS));
  }

  @Bean
  FakeUpstreamMembershipReader fakeUpstreamMembershipReader() {
    return new FakeUpstreamMembershipReader();
  }

  @Bean
  FakeUpstreamProfileReader fakeUpstreamProfileReader() {
    return new FakeUpstreamProfileReader();
  }

  @Bean
  FakeUpstreamTaxonomyReader fakeUpstreamTaxonomyReader() {
    return new FakeUpstreamTaxonomyReader();
  }
}
