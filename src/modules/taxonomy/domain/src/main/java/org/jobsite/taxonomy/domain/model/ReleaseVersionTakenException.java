package org.jobsite.taxonomy.domain.model;

import org.jobsite.buildingblocks.sharedkernel.TaxonomyVersion;

/**
 * Thrown by a {@code TaxonomyReleaseRepository} when the release version already exists (primary
 * key on {@code taxonomy_release.version}): another publisher won the race. The publish handler
 * maps it to {@code TAXONOMY_CONCURRENT_PUBLISH} (Q-BC02-P07).
 */
public final class ReleaseVersionTakenException extends RuntimeException {

  private static final long serialVersionUID = 1L;

  public ReleaseVersionTakenException(TaxonomyVersion version, Throwable cause) {
    super("taxonomy release " + version.value() + " already exists", cause);
  }
}
