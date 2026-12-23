package org.jobsite.cvjobanalysis.domain.model;

import java.util.Objects;
import java.util.Set;
import org.jobsite.buildingblocks.domain.ValueObject;
import org.jobsite.buildingblocks.sharedkernel.TaxonomyVersion;

/** The changes of one taxonomy release that can affect a profile. */
public record TaxonomyChangeSet(TaxonomyVersion version, Set<TaxonomyChange> changes)
    implements ValueObject {

  public TaxonomyChangeSet {
    Objects.requireNonNull(version, "version");
    changes = Set.copyOf(Objects.requireNonNull(changes, "changes"));
  }
}
