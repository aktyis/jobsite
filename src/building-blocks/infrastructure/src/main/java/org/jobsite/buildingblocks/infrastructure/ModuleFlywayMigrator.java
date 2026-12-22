package org.jobsite.buildingblocks.infrastructure;

import java.util.Arrays;
import java.util.HashSet;
import java.util.List;
import java.util.Objects;
import java.util.Set;
import javax.sql.DataSource;
import org.flywaydb.core.Flyway;
import org.flywaydb.core.api.MigrationState;
import org.flywaydb.core.api.configuration.FluentConfiguration;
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
 * therefore only touch the kernel tables (outbox, inbox), which no module migration changes ({@code
 * KernelMigrationScopeTest} checks this).
 *
 * <p><b>Rollback.</b> Once a schema has {@code 0.n} applied above which module versions already
 * were, an older binary that does not know {@code 0.n} sees it as MISSING. Both passes ignore
 * MISSING versions, and {@link #requireOnlyKernelVersionsMissing} refuses the start if a MISSING
 * version is a module one, so only kernel migrations are tolerated. A kernel migration must
 * therefore stay backward compatible with the previous binary (additive: indexes, nullable
 * columns).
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
      requireOnlyKernelVersionsMissing(module);
      int kernel = migrateKernelLane(module);
      // 2. module lane: everything, strictly in order (and validated)
      int all = configure(module).load().migrate().migrationsExecuted;
      log.info("Flyway schema {}: {} migration(s) applied", module.id().schema(), kernel + all);
    }
  }

  /**
   * Pass 1, the kernel lane: applies pending {@code V0_<n>} only, even below already applied module
   * versions; never a module migration (target {@link #KERNEL_LANE_TARGET}).
   *
   * @return the number of migrations applied
   */
  int migrateKernelLane(ModuleDescriptor module) {
    return configure(module)
        .outOfOrder(true)
        .target(KERNEL_LANE_TARGET)
        .load()
        .migrate()
        .migrationsExecuted;
  }

  /**
   * Rollback tolerance (review KERNEL-W3 S1): a binary older than a kernel migration sees its
   * applied {@code 0.n} as MISSING (applied, not resolved, below the highest resolved version);
   * both passes ignore MISSING so that binary still starts. Flyway cannot scope that pattern to a
   * version, so this check refuses any MISSING version that is not a kernel {@code 0.x} one: an
   * unknown applied module migration still fails the startup.
   *
   * @throws IllegalStateException if an applied module migration is not resolved
   */
  void requireOnlyKernelVersionsMissing(ModuleDescriptor module) {
    List<String> missingModuleVersions =
        Arrays.stream(configure(module).load().info().all())
            .filter(i ->
                i.getState() == MigrationState.MISSING_SUCCESS
                    || i.getState() == MigrationState.MISSING_FAILED)
            .filter(i -> i.getVersion() == null || i.getVersion().getMajor().signum() != 0)
            .map(i -> String.valueOf(i.getVersion()))
            .toList();
    if (!missingModuleVersions.isEmpty()) {
      throw new IllegalStateException(
          "Flyway schema "
              + module.id().schema()
              + ": applied module migration(s) "
              + missingModuleVersions
              + " not found on the classpath");
    }
  }

  private FluentConfiguration configure(ModuleDescriptor module) {
    String schema = module.id().schema();
    return Flyway.configure()
        .dataSource(dataSource)
        .schemas(schema)
        .defaultSchema(schema)
        .createSchemas(true)
        .table("flyway_schema_history")
        .locations(KERNEL_LOCATION, module.flywayLocation())
        // FUTURE: newer module versions (Flyway default); MISSING: see
        // requireOnlyKernelVersionsMissing, which allows kernel 0.x versions only
        .ignoreMigrationPatterns("*:future", "*:missing");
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
