package org.jobsite.notification.integration.support;

import java.time.Instant;
import java.time.temporal.ChronoUnit;
import org.jobsite.buildingblocks.testing.MutableClock;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Primary;

/**
 * Test beans of the BC-15 integration context (slice plan rule 15): fakes of the upstream {@code
 * contracts.api} of BC-01 {@code ContactLookup}, BC-05 {@code EmployerMembershipReader} and BC-07
 * {@code JobPostingReader}, the controllable provider gateway under the bean name {@code
 * notificationGatewayDelegate} (the module registers its logging stub only when no bean of that
 * name exists, and wraps whichever it finds in the guard), and a {@code @Primary} {@link
 * MutableClock} that starts at the real current time (millisecond precision) and only ever moves
 * forward.
 */
@TestConfiguration(proxyBeanMethods = false)
public class UpstreamFakesConfiguration {

  @Bean
  @Primary
  MutableClock testClock() {
    return new MutableClock(Instant.now().truncatedTo(ChronoUnit.MILLIS));
  }

  @Bean
  FakeUpstreamContactLookup fakeUpstreamContactLookup() {
    return new FakeUpstreamContactLookup();
  }

  @Bean
  FakeUpstreamMembershipReader fakeUpstreamMembershipReader() {
    return new FakeUpstreamMembershipReader();
  }

  @Bean
  FakeUpstreamJobPostingReader fakeUpstreamJobPostingReader() {
    return new FakeUpstreamJobPostingReader();
  }

  @Bean(name = "notificationGatewayDelegate")
  ControllableGateway notificationGatewayDelegate() {
    return new ControllableGateway();
  }
}
