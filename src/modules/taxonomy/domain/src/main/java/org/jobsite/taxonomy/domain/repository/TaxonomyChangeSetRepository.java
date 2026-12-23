package org.jobsite.taxonomy.domain.repository;

import java.util.Optional;
import org.jobsite.taxonomy.domain.model.ChangeSetId;
import org.jobsite.taxonomy.domain.model.TaxonomyChangeSet;

/** Draft change sets (BC-02 §11 {@code taxonomy_change_set}, {@code proposed_change}). */
public interface TaxonomyChangeSetRepository {

  /** The OPEN change set, without a lock. */
  Optional<TaxonomyChangeSet> findOpen();

  /** The OPEN change set, locked for the rest of the transaction. */
  Optional<TaxonomyChangeSet> findOpenForUpdate();

  /** A change set by id, locked for the rest of the transaction, any status (Q-BC02-P07). */
  Optional<TaxonomyChangeSet> findByIdForUpdate(ChangeSetId id);

  void save(TaxonomyChangeSet changeSet);
}
