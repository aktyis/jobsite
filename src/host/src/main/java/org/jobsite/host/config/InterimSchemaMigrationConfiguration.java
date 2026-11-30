package org.jobsite.host.config;

import java.util.List;
import javax.sql.DataSource;
import org.flywaydb.core.Flyway;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.InitializingBean;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/**
 * INTERIM (Phase 1 step 1.1): one Flyway run per module schema, as specified in Foundations 7.4.
 *
 * <p>Replaced in step 1.4 by {@code ModuleFlywayMigrator} in building-blocks-infrastructure, which
 * is driven by {@code ModuleDescriptor} beans. Then set {@code
 * jobsite.flyway.interim.enabled=false} (or delete this class).
 */
@Configuration(proxyBeanMethods = false)
@ConditionalOnProperty(name = "jobsite.flyway.interim.enabled", havingValue = "true")
public class InterimSchemaMigrationConfiguration {

  private static final Logger log =
      LoggerFactory.getLogger(InterimSchemaMigrationConfiguration.class);

  @Bean
  InitializingBean interimModuleSchemaMigrations(
      DataSource dataSource, @Value("${jobsite.flyway.interim.schemas}") List<String> schemas) {
    return () -> {
      for (String schema : schemas) {
        var result =
            Flyway.configure()
                .dataSource(dataSource)
                .schemas(schema)
                .defaultSchema(schema)
                .createSchemas(true)
                .table("flyway_schema_history")
                .locations("classpath:db/kernel", "classpath:db/migration/" + schema)
                .load()
                .migrate();
        log.info("Flyway schema {}: {} migration(s) applied", schema, result.migrationsExecuted);
      }
    };
  }
}
