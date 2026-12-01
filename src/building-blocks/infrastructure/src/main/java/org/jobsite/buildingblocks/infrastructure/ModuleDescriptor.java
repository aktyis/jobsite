package org.jobsite.buildingblocks.infrastructure;

import java.util.Objects;
import org.jobsite.buildingblocks.application.ModuleId;

/**
 * Declared by every {@code <Pkg>ModuleConfiguration} (Foundations §5.8): drives the per-schema
 * Flyway run (§7.4) and the set of outboxes and inboxes the relay and the inbox processor poll.
 *
 * @param id the module
 * @param flywayLocation the module's migrations, {@code "classpath:db/migration/<schema>"}
 */
public record ModuleDescriptor(ModuleId id, String flywayLocation) {

  /** Requires both parts. */
  public ModuleDescriptor {
    Objects.requireNonNull(id, "id");
    Objects.requireNonNull(flywayLocation, "flywayLocation");
    if (flywayLocation.isBlank()) {
      throw new IllegalArgumentException("flywayLocation must not be blank");
    }
  }

  /** The conventional descriptor: migrations in {@code classpath:db/migration/<schema>}. */
  public static ModuleDescriptor of(ModuleId id) {
    return new ModuleDescriptor(id, "classpath:db/migration/" + id.schema());
  }
}
