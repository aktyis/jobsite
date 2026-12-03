package org.jobsite.taxonomy.acceptance.support;

import java.util.EnumMap;
import java.util.Map;
import java.util.Optional;
import org.jobsite.taxonomy.domain.model.ReferenceList;
import org.jobsite.taxonomy.domain.model.ReferenceListKey;
import org.jobsite.taxonomy.domain.repository.ReferenceListRepository;

/**
 * Fake {@link ReferenceListRepository}: a map by key. It starts EMPTY (no V4 seed in memory): the
 * six lists are fixed by code (§5.4), so a list that was never saved is treated by the application
 * as an empty list of that key (build/trace/BC-02.md "Test seam" TS-6).
 */
public final class InMemoryReferenceListRepository implements ReferenceListRepository {

  private final Map<ReferenceListKey, ReferenceList> byKey = new EnumMap<>(ReferenceListKey.class);

  @Override
  public synchronized Optional<ReferenceList> findByKey(ReferenceListKey key) {
    return Optional.ofNullable(byKey.get(key));
  }

  @Override
  public synchronized void save(ReferenceList list) {
    byKey.put(list.key(), list);
  }
}
