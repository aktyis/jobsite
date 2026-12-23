package org.jobsite.buildingblocks.domain;

import java.util.UUID;

/**
 * Source of new UUIDs (Foundations §3.4, §5.1). Injected everywhere a new identity is created, so
 * that {@code UUID.randomUUID()} never appears in domain or application code (ArchUnit R8).
 * Production: {@code RandomIdGenerator}; tests: {@code SequentialIdGenerator}.
 */
@FunctionalInterface
public interface IdGenerator {

  /** A new, unique UUID. */
  UUID newUuid();
}
