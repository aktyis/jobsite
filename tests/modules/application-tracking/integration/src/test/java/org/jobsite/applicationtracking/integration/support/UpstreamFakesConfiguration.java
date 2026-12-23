package org.jobsite.applicationtracking.integration.support;

import java.time.Instant;
import java.time.temporal.ChronoUnit;
import org.jobsite.buildingblocks.testing.MutableClock;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Primary;

/**
 * Test beans of the BC-13 integration context (slice plan rule 16): fakes of the upstream {@code
 * contracts.api} of BC-07 {@code JobPostingReader}, BC-04 {@code SeekerProfileReader}, BC-05 {@code
 * EmployerMembershipReader} and {@code EmployerPublicProfileReader} and BC-03 {@code
 * DocumentStore}, and a {@code @Primary} {@link MutableClock} that starts at the real current time
 * (millisecond precision) and only ever moves forward.
 */
@TestConfiguration(proxyBeanMethods = false)
public class UpstreamFakesConfiguration {

  @Bean
  @Primary
  MutableClock testClock() {
    return new MutableClock(Instant.now().truncatedTo(ChronoUnit.MILLIS));
  }

  @Bean
  FakeUpstreamJobPostingReader fakeUpstreamJobPostingReader() {
    return new FakeUpstreamJobPostingReader();
  }

  @Bean
  FakeUpstreamSeekerProfileReader fakeUpstreamSeekerProfileReader() {
    return new FakeUpstreamSeekerProfileReader();
  }

  @Bean
  FakeUpstreamMembershipReader fakeUpstreamMembershipReader() {
    return new FakeUpstreamMembershipReader();
  }

  @Bean
  FakeUpstreamEmployerProfileReader fakeUpstreamEmployerProfileReader() {
    return new FakeUpstreamEmployerProfileReader();
  }

  @Bean
  FakeUpstreamDocumentStore fakeUpstreamDocumentStore() {
    return new FakeUpstreamDocumentStore();
  }
}
