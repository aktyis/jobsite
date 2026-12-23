package org.jobsite.jobdiscovery.infratest;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.verifyNoInteractions;

import java.util.UUID;
import java.util.concurrent.TimeUnit;
import org.jobsite.buildingblocks.application.HandlerSet;
import org.jobsite.buildingblocks.sharedkernel.JobSeekerId;
import org.jobsite.jobdiscovery.domain.repository.PurgedSeekerRepository;
import org.jobsite.jobdiscovery.domain.repository.SavedSearchRepository;
import org.jobsite.jobdiscovery.infrastructure.config.JobDiscoveryProperties;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.Timeout;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.test.context.ActiveProfiles;

/**
 * BC-12 in a context of its own: no bean cycle, the schema job_discovery migrated, no upstream or
 * OpenSearch call while the context is built (the index initializer is not fatal and retries in the
 * background).
 */
@SpringBootTest(
    classes = InfraTestApplication.class,
    properties = {
      "spring.jpa.open-in-view=false",
      "spring.jpa.hibernate.ddl-auto=none",
      "jobsite.security.mode=stub",
      "jobsite.opensearch.url=http://localhost:1",
      "jobsite.job-discovery.index-reconciler.enabled=false",
      "jobsite.job-discovery.opensearch.init-fatal=false"
    })
@ActiveProfiles("it")
@Tag("BC-12")
@Timeout(value = 180, unit = TimeUnit.SECONDS)
class HostCompositionIT {

  @Autowired HandlerSet handlers;
  @Autowired JobDiscoveryProperties properties;
  @Autowired PurgedSeekerRepository purged;
  @Autowired SavedSearchRepository searches;
  @Autowired JdbcClient jdbc;

  @Test
  void contextStartsWithoutTouchingAnyUpstream() {
    verifyNoInteractions(
        InfraTestApplication.POSTINGS,
        InfraTestApplication.EMPLOYERS,
        InfraTestApplication.RANKED,
        InfraTestApplication.UNDERSTANDING,
        InfraTestApplication.TAXONOMY,
        InfraTestApplication.DOCUMENTS,
        InfraTestApplication.CONTENT);
    assertThat(handlers.module().folder()).isEqualTo("job-discovery");
    assertThat(handlers.commandHandlers()).hasSize(10);
    assertThat(handlers.queryHandlers()).hasSize(6);
    assertThat(handlers.eventHandlers()).hasSize(15);
  }

  @Test
  void schemaIsMigratedAndRepositoriesWork() {
    JobSeekerId seeker = new JobSeekerId(UUID.randomUUID());
    assertThat(purged.isPurged(seeker)).isFalse();
    assertThat(searches.findByOwner(seeker)).isEmpty();
    assertThat(
            jdbc.sql(
                    "SELECT count(*) FROM information_schema.tables WHERE table_schema = 'job_discovery'")
                .query(Long.class)
                .single())
        .isGreaterThanOrEqualTo(6);
  }

  @Test
  void propertiesCarryTheDefaultsOfTheSlicePlan() {
    assertThat(properties.matching().timeout()).hasMillis(800);
    assertThat(properties.queryUnderstanding().timeout()).hasMillis(500);
    assertThat(properties.search().topN()).isEqualTo(200);
  }
}
