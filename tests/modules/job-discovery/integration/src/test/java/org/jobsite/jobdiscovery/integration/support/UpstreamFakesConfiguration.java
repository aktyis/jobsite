package org.jobsite.jobdiscovery.integration.support;

import java.time.Instant;
import java.time.temporal.ChronoUnit;
import org.jobsite.buildingblocks.testing.MutableClock;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Primary;

/**
 * Test beans of the BC-12 integration context (trace TS-17): fakes of the BC-07 {@code
 * JobPostingReader}, BC-05 {@code EmployerPublicProfileReader}, BC-11 {@code RankedResultsReader},
 * BC-09 {@code QueryUnderstanding}, BC-02 {@code TaxonomyReader}, BC-03 {@code DocumentStore} and
 * BC-06 {@code ContentQueries}, and a {@code @Primary} {@link MutableClock} at the real current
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
  FakeUpstreamJobPostingReader fakeUpstreamJobPostingReader() {
    return new FakeUpstreamJobPostingReader();
  }

  @Bean
  FakeUpstreamEmployerPublicProfileReader fakeUpstreamEmployerPublicProfileReader() {
    return new FakeUpstreamEmployerPublicProfileReader();
  }

  @Bean
  FakeUpstreamRankedResultsReader fakeUpstreamRankedResultsReader() {
    return new FakeUpstreamRankedResultsReader();
  }

  @Bean
  FakeUpstreamQueryUnderstanding fakeUpstreamQueryUnderstanding() {
    return new FakeUpstreamQueryUnderstanding();
  }

  @Bean
  FakeUpstreamTaxonomyReader fakeUpstreamTaxonomyReader() {
    return new FakeUpstreamTaxonomyReader();
  }

  @Bean
  FakeUpstreamDocumentStore fakeUpstreamDocumentStore() {
    return new FakeUpstreamDocumentStore();
  }

  @Bean
  FakeUpstreamContentQueries fakeUpstreamContentQueries() {
    return new FakeUpstreamContentQueries();
  }
}
