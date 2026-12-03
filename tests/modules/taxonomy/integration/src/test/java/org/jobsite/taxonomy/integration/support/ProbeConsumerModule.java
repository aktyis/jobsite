package org.jobsite.taxonomy.integration.support;

import java.util.List;
import org.jobsite.buildingblocks.application.HandlerSet;
import org.jobsite.buildingblocks.application.IntegrationEventHandler;
import org.jobsite.buildingblocks.application.ModuleId;
import org.jobsite.buildingblocks.contracts.EventEnvelope;
import org.jobsite.buildingblocks.domain.Result;
import org.jobsite.buildingblocks.infrastructure.ModuleDescriptor;
import org.jobsite.taxonomy.contracts.events.TaxonomyUpdated;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.jdbc.core.simple.JdbcClient;

/**
 * A test-only consumer of {@code TaxonomyUpdated} (#36), wired like a real module (Foundations
 * §5.6, §5.8): its own schema {@code taxonomy_probe} (kernel outbox/inbox + table {@code received})
 * and one subscriber that records every delivered release in commit order. It stands in for the
 * real consumers (BC-04, 07, 09, 12) for T-BC02-I10 and the inbox dedupe check; it is not a module
 * stub (slice plan S3).
 */
@Configuration(proxyBeanMethods = false)
public class ProbeConsumerModule {

  public static final ModuleId PROBE = new ModuleId("taxonomy-probe");
  public static final String SCHEMA = "taxonomy_probe";
  public static final String HANDLER = "taxonomy-probe.OnTaxonomyUpdated";

  @Bean
  ModuleDescriptor taxonomyProbeModule() {
    return new ModuleDescriptor(PROBE, "classpath:db/migration/" + SCHEMA);
  }

  @Bean
  HandlerSet taxonomyProbeHandlers(JdbcClient jdbc) {
    return new HandlerSet(PROBE, List.of(), List.of(), List.of(new OnTaxonomyUpdated(jdbc)));
  }

  /** Records (event id, version, aggregate id) of each delivered #36 in the inbox transaction. */
  static final class OnTaxonomyUpdated implements IntegrationEventHandler<TaxonomyUpdated> {

    private final JdbcClient jdbc;

    OnTaxonomyUpdated(JdbcClient jdbc) {
      this.jdbc = jdbc;
    }

    @Override
    public Class<TaxonomyUpdated> eventType() {
      return TaxonomyUpdated.class;
    }

    @Override
    public String name() {
      return HANDLER;
    }

    @Override
    public Result<Void> handle(EventEnvelope<TaxonomyUpdated> envelope) {
      jdbc.sql(
              "INSERT INTO "
                  + SCHEMA
                  + ".received (event_id, taxonomy_version, aggregate_id, change_count)"
                  + " VALUES (:e, :v, :a, :c)")
          .param("e", envelope.eventId())
          .param("v", envelope.payload().taxonomyVersion().value())
          .param("a", envelope.aggregateId())
          .param("c", envelope.payload().changes().size())
          .update();
      return Result.success();
    }
  }
}
