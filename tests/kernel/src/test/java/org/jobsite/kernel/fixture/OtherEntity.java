package org.jobsite.kernel.fixture;

import org.jobsite.buildingblocks.domain.Entity;

/** Test-only entity of an unrelated class that uses the same id type (K-02). */
public final class OtherEntity extends Entity<SampleId> {

  public OtherEntity(SampleId id) {
    super(id);
  }
}
