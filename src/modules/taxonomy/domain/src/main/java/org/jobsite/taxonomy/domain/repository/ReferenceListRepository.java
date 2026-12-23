package org.jobsite.taxonomy.domain.repository;

import java.util.Optional;
import org.jobsite.taxonomy.domain.model.ReferenceList;
import org.jobsite.taxonomy.domain.model.ReferenceListKey;

/**
 * Reference lists with their items (BC-02 §11). A list that was never saved is treated as an empty
 * list of that key (lists are fixed by code).
 */
public interface ReferenceListRepository {

  Optional<ReferenceList> findByKey(ReferenceListKey key);

  void save(ReferenceList list);
}
