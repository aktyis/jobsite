package org.jobsite.taxonomy.acceptance.support;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import org.jobsite.taxonomy.domain.model.ChangeSetId;
import org.jobsite.taxonomy.domain.model.ChangeSetStatus;
import org.jobsite.taxonomy.domain.model.TaxonomyChangeSet;
import org.jobsite.taxonomy.domain.repository.TaxonomyChangeSetRepository;

/** Fake {@link TaxonomyChangeSetRepository}: a map by id; "for update" needs no lock in memory. */
public final class InMemoryTaxonomyChangeSetRepository implements TaxonomyChangeSetRepository {

  private final Map<ChangeSetId, TaxonomyChangeSet> byId = new LinkedHashMap<>();

  @Override
  public synchronized Optional<TaxonomyChangeSet> findOpen() {
    return byId.values().stream().filter(c -> c.status() == ChangeSetStatus.OPEN).findFirst();
  }

  @Override
  public synchronized Optional<TaxonomyChangeSet> findOpenForUpdate() {
    return findOpen();
  }

  @Override
  public synchronized Optional<TaxonomyChangeSet> findByIdForUpdate(ChangeSetId id) {
    return Optional.ofNullable(byId.get(id));
  }

  @Override
  public synchronized void save(TaxonomyChangeSet changeSet) {
    byId.put(changeSet.id(), changeSet);
  }

  /** Every change set saved so far, in first-save order (test inspection only). */
  public synchronized List<TaxonomyChangeSet> all() {
    return List.copyOf(byId.values());
  }
}
