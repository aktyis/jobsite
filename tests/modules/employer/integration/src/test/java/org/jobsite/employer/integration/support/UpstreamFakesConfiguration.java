package org.jobsite.employer.integration.support;

import java.time.Instant;
import java.time.temporal.ChronoUnit;
import org.jobsite.buildingblocks.testing.MutableClock;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Primary;
import org.springframework.jdbc.core.simple.JdbcClient;

/**
 * Test beans of the BC-05 integration context: fakes of the upstream contracts BC-05 calls (BC-01
 * {@code IdentityProvider}, BC-02 {@code TaxonomyReader}, BC-03 {@code DocumentStore}; plan rule
 * 12), the {@code @Primary} {@link RegistrySpy} over the production stub registry, and a
 * {@code @Primary} {@link MutableClock} at the real current time (reconciler and lease tests move
 * it).
 */
@TestConfiguration(proxyBeanMethods = false)
public class UpstreamFakesConfiguration {

  @Bean
  @Primary
  MutableClock testClock() {
    return new MutableClock(Instant.now().truncatedTo(ChronoUnit.MILLIS));
  }

  @Bean
  FakeIdentityProvider fakeIdentityProvider() {
    return new FakeIdentityProvider();
  }

  @Bean
  FakeUpstreamTaxonomyReader fakeUpstreamTaxonomyReader() {
    return new FakeUpstreamTaxonomyReader();
  }

  @Bean
  FakeUpstreamDocumentStore fakeUpstreamDocumentStore(MutableClock clock) {
    return new FakeUpstreamDocumentStore(clock);
  }

  @Bean
  @Primary
  RegistrySpy registrySpy(JdbcClient jdbc) {
    return new RegistrySpy(jdbc);
  }
}
