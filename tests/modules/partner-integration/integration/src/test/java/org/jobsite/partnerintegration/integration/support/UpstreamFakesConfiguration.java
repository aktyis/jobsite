package org.jobsite.partnerintegration.integration.support;

import java.time.Instant;
import java.time.temporal.ChronoUnit;
import org.jobsite.buildingblocks.testing.MutableClock;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Primary;

/**
 * Test beans of the BC-08 integration context (slice plan rule 12): BC-07 is not built this wave,
 * so its frozen contract {@code JobPostingSchemaCompliance} is the test bean {@link
 * StubJobSchemaCompliance} (XR-46; replaced by the real BC-07 facade in Phase 4); BC-06 {@code
 * ContentQueries} is {@link FakeContentQueries}; a {@code @Primary} {@link MutableClock} at the
 * real current time (the reclaim test moves it).
 */
@TestConfiguration(proxyBeanMethods = false)
public class UpstreamFakesConfiguration {

  @Bean
  @Primary
  MutableClock testClock() {
    return new MutableClock(Instant.now().truncatedTo(ChronoUnit.MILLIS));
  }

  @Bean
  StubJobSchemaCompliance stubJobSchemaCompliance() {
    return new StubJobSchemaCompliance();
  }

  @Bean
  FakeContentQueries fakeContentQueries() {
    return new FakeContentQueries();
  }
}
