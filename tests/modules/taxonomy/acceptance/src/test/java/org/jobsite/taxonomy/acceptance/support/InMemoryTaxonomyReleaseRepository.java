package org.jobsite.taxonomy.acceptance.support;

import java.util.List;
import java.util.Optional;
import java.util.TreeMap;
import org.jobsite.buildingblocks.sharedkernel.TaxonomyVersion;
import org.jobsite.taxonomy.domain.model.TaxonomyRelease;
import org.jobsite.taxonomy.domain.repository.TaxonomyReleaseRepository;

/**
 * Fake {@link TaxonomyReleaseRepository}: a sorted map by version. Saving an existing version
 * throws, like the primary key on {@code taxonomy_release.version}. It starts empty (no baseline
 * release in memory), so the first publish in an acceptance test is release 1.
 */
public final class InMemoryTaxonomyReleaseRepository implements TaxonomyReleaseRepository {

  private final TreeMap<Long, TaxonomyRelease> byVersion = new TreeMap<>();

  @Override
  public synchronized Optional<TaxonomyVersion> latestVersion() {
    return byVersion.isEmpty()
        ? Optional.empty()
        : Optional.of(new TaxonomyVersion(byVersion.lastKey()));
  }

  @Override
  public synchronized Optional<TaxonomyRelease> findByVersion(TaxonomyVersion version) {
    return Optional.ofNullable(byVersion.get(version.value()));
  }

  @Override
  public synchronized List<TaxonomyRelease> findSince(TaxonomyVersion exclusive) {
    return List.copyOf(byVersion.tailMap(exclusive.value(), false).values());
  }

  @Override
  public synchronized List<TaxonomyRelease> findPage(int page, int size) {
    return byVersion.descendingMap().values().stream()
        .skip((long) page * size)
        .limit(size)
        .toList();
  }

  @Override
  public synchronized long count() {
    return byVersion.size();
  }

  @Override
  public synchronized void save(TaxonomyRelease release) {
    long v = release.version().value();
    if (byVersion.containsKey(v)) {
      throw new IllegalStateException("duplicate key: taxonomy_release.version = " + v);
    }
    byVersion.put(v, release);
  }

  /** Every release, ascending (test inspection only). */
  public synchronized List<TaxonomyRelease> all() {
    return List.copyOf(byVersion.values());
  }
}
