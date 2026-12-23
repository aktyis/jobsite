package org.jobsite.taxonomy.domain.policy;

import java.util.Optional;
import org.jobsite.buildingblocks.sharedkernel.TaxonomyVersion;

/** INV-BC02-08: versions start at 1 and increase by exactly 1 (BC-02 §7). */
public final class ReleaseVersionPolicy {

  /** {@code current.next()}, or {@code TaxonomyVersion(1)} when there is no release yet. */
  public TaxonomyVersion next(Optional<TaxonomyVersion> current) {
    return current.map(TaxonomyVersion::next).orElseGet(() -> new TaxonomyVersion(1));
  }
}
