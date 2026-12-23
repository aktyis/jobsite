package org.jobsite.kernel.fixture;

/** Test-only subclass of {@link SampleEntity}: a different concrete class with the same id. */
public final class DerivedSampleEntity extends SampleEntity {

  public DerivedSampleEntity(SampleId id) {
    super(id);
  }
}
