package org.jobsite.buildingblocks.infrastructure;

import java.util.HashSet;
import java.util.List;
import java.util.Objects;
import java.util.Set;
import javax.sql.DataSource;
import org.flywaydb.core.Flyway;
import org.flywaydb.core.api.configuration.FluentConfiguration;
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
 *
 * <p><b>Two lanes per schema.</b> Kernel migrations are {@code V0_<n>} and module migrations {@code
 * V<n>} with n >= 1 (R22), so a kernel migration added after a schema already has module migrations
 * (e.g. {@code V0_2__message_retention}) has a lower version than what is applied; a plain Flyway
 * run refuses it ("resolved migration not applied"). Each schema is therefore migrated twice: first
 * the kernel lane ({@code outOfOrder}, target {@link #KERNEL_LANE_TARGET}: only pending {@code
 * V0_<n>}), then everything in order. On an empty schema this is the same order as before ({@code
 * V0_*} then {@code V1…}); module migrations are never applied out of order. Kernel migrations must
 * therefore only touch the kernel tables (outbox, inbox), which no module migration changes.
 */
public final class ModuleFlywayMigrator implements InitializingBean {

  /** Location of the kernel migrations (R22). */
  public static final String KERNEL_LOCATION = "classpath:db/kernel";

  /**
   * Upper bound of the kernel version lane: every {@code V0_<n>} is below it, every module version
   * ({@code V<n>}, n >= 1, R22) above it. The trailing {@code ?} tells Flyway that no migration has
   * this exact version.
   */
  static final String KERNEL_LANE_TARGET = "0." + Integer.MAX_VALUE + "?";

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
      // 1. kernel lane: pending V0_<n> only, even below already applied module versions
      MigrateResult kernel =
          configure(schema, module).outOfOrder(true).target(KERNEL_LANE_TARGET).load().migrate();
      // 2. module lane: everything, strictly in order (and validated)
      MigrateResult all = configure(schema, module).load().migrate();
      log.info(
          "Flyway schema {}: {} migration(s) applied",
          schema,
          kernel.migrationsExecuted + all.migrationsExecuted);
    }
  }

  private FluentConfiguration configure(String schema, ModuleDescriptor module) {
    return Flyway.configure()
        .dataSource(dataSource)
        .schemas(schema)
        .defaultSchema(schema)
        .createSchemas(true)
        .table("flyway_schema_history")
        .locations(KERNEL_LOCATION, module.flywayLocation());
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
