package org.jobsite.jobseekerprofile.integration.support;

import java.time.Instant;
import java.time.temporal.ChronoUnit;
import org.jobsite.buildingblocks.testing.MutableClock;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Primary;

/**
 * Test beans of the BC-04 integration tests: the only {@code @Primary} {@link java.time.Clock} (a
 * {@link MutableClock} at the real current time, so the kernel relay and inbox behave normally and
 * the reconciler tests can move time forward) and the upstream {@code contracts.api} stubs. No test
 * moves the clock backwards.
 */
@TestConfiguration(proxyBeanMethods = false)
public class TestPortsConfiguration {

  @Bean
  @Primary
  MutableClock testClock() {
    return new MutableClock(Instant.now().truncatedTo(ChronoUnit.MILLIS));
  }

  @Bean
  StubIdentityProvider stubIdentityProvider() {
    return new StubIdentityProvider();
  }

  @Bean
  StubTaxonomyReader stubTaxonomyReader() {
    return new StubTaxonomyReader();
  }

  @Bean
  StubDocumentStore stubDocumentStore(MutableClock clock) {
    return new StubDocumentStore(clock);
  }

  @Bean
  StubParsedResumeReader stubParsedResumeReader() {
    return new StubParsedResumeReader();
  }
}
