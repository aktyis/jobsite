package org.jobsite.taxonomy.domain.model;

import java.util.Objects;
import org.jobsite.buildingblocks.domain.Identifier;
import org.jobsite.buildingblocks.sharedkernel.TaxonomyVersion;

/**
 * Identity of a {@link TaxonomyRelease}: its version.
 *
 * @param version the release version
 */
public record TaxonomyReleaseId(TaxonomyVersion version) implements Identifier {

  public TaxonomyReleaseId {
    Objects.requireNonNull(version, "version");
  }
}
