package org.jobsite.kernel.fixture;

import org.jobsite.buildingblocks.domain.Entity;

/** Test-only entity; not final so that {@link DerivedSampleEntity} can extend it (K-02). */
public class SampleEntity extends Entity<SampleId> {

  public SampleEntity(SampleId id) {
    super(id);
  }
}
