package org.jobsite.buildingblocks.domain;

import java.util.UUID;

/**
 * UUID-backed identity: {@code record <Name>Id(UUID value) implements TypedId} (Foundations §3.2,
 * ArchUnit R15). Opaque: never parsed for meaning.
 */
public interface TypedId extends Identifier {

  /** The UUID; never {@code null}. */
  UUID value();
}
