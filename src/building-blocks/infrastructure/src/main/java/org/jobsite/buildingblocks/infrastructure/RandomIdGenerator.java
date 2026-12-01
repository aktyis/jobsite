package org.jobsite.buildingblocks.infrastructure;

import java.util.UUID;
import org.jobsite.buildingblocks.domain.IdGenerator;

/** Production {@link IdGenerator}: random (version 4) UUIDs (Foundations §5.8). */
public final class RandomIdGenerator implements IdGenerator {

  @Override
  public UUID newUuid() {
    return UUID.randomUUID();
  }
}
