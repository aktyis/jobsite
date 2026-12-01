package org.jobsite.buildingblocks.infrastructure;

import java.util.HashSet;
import java.util.List;
import java.util.Objects;
import java.util.Set;
import javax.sql.DataSource;
import org.flywaydb.core.Flyway;
import org.flywaydb.core.api.output.MigrateResult;
import org.jobsite.buildingblocks.application.ModuleId;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.InitializingBean;

/**
 * One Flyway run per module schema at startup, before the relay starts (Foundations §7.4): kernel
 * migrations ({@code classpath:db/kernel}: outbox, inbox) plus the module's own, history table
 * {@code <schema>.flyway_schema_history}, in the order of the descriptor beans ({@code @Order},
 * else declaration order). Schemas never reference each other (§6.4), so the order only affects
 * logs; the kernel does not name any module (review arch N1).
 */
public final class ModuleFlywayMigrator implements InitializingBean {

  /** Location of the kernel migrations (R22). */
  public static final String KERNEL_LOCATION = "classpath:db/kernel";

  private static final Logger log = LoggerFactory.getLogger(ModuleFlywayMigrator.class);

  private final DataSource dataSource;
  private final List<ModuleDescriptor> modules;

  /**
   * @throws IllegalStateException if two descriptors declare the same module
   */
  public ModuleFlywayMigrator(DataSource dataSource, List<ModuleDescriptor> descriptors) {
    this.dataSource = Objects.requireNonNull(dataSource, "dataSource");
    this.modules = ordered(descriptors);
  }

  /** The descriptors in migration order. */
  public List<ModuleDescriptor> modules() {
    return modules;
  }

  @Override
  public void afterPropertiesSet() {
    migrate();
  }

  /** Migrates every module schema. */
  public void migrate() {
    for (ModuleDescriptor module : modules) {
      String schema = module.id().schema();
      MigrateResult result =
          Flyway.configure()
              .dataSource(dataSource)
              .schemas(schema)
              .defaultSchema(schema)
              .createSchemas(true)
              .table("flyway_schema_history")
              .locations(KERNEL_LOCATION, module.flywayLocation())
              .load()
              .migrate();
      log.info("Flyway schema {}: {} migration(s) applied", schema, result.migrationsExecuted);
    }
  }

  static List<ModuleDescriptor> ordered(List<ModuleDescriptor> descriptors) {
    Set<ModuleId> seen = new HashSet<>();
    for (ModuleDescriptor d : descriptors) {
      if (!seen.add(d.id())) {
        throw new IllegalStateException("two ModuleDescriptors for module " + d.id());
      }
    }
    return List.copyOf(descriptors);
  }
}
