package org.jobsite.taxonomy.domain.repository;

import java.util.List;
import java.util.Optional;
import org.jobsite.buildingblocks.sharedkernel.TaxonomyVersion;
import org.jobsite.taxonomy.domain.model.TaxonomyRelease;

/** The release log (BC-02 §11 {@code taxonomy_release}, {@code taxonomy_release_change}). */
public interface TaxonomyReleaseRepository {

  Optional<TaxonomyVersion> latestVersion();

  Optional<TaxonomyRelease> findByVersion(TaxonomyVersion version);

  /** Releases after {@code exclusive}, ascending. */
  List<TaxonomyRelease> findSince(TaxonomyVersion exclusive);

  /** One page of releases (newest first). */
  List<TaxonomyRelease> findPage(int page, int size);

  long count();

  /**
   * Inserts a release; an existing version fails with {@code ReleaseVersionTakenException} (or
   * another runtime exception) — releases are never updated.
   */
  void save(TaxonomyRelease release);
}
