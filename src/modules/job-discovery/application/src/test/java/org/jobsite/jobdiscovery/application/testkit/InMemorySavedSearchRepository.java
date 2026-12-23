package org.jobsite.jobdiscovery.application.testkit;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import org.jobsite.buildingblocks.sharedkernel.JobSeekerId;
import org.jobsite.jobdiscovery.domain.model.SavedSearch;
import org.jobsite.jobdiscovery.domain.model.SavedSearchId;
import org.jobsite.jobdiscovery.domain.repository.SavedSearchRepository;

/** In-memory saved searches keyed by id. */
public final class InMemorySavedSearchRepository extends MapStore<SavedSearchId, SavedSearch>
    implements SavedSearchRepository {

  @Override
  public Optional<SavedSearch> findById(SavedSearchId id) {
    return Optional.ofNullable(rows.get(id));
  }

  @Override
  public List<SavedSearch> findByOwner(JobSeekerId owner) {
    return rows.values().stream().filter(s -> s.ownerId().equals(owner)).toList();
  }

  @Override
  public boolean nameTaken(JobSeekerId owner, String normalizedName, SavedSearchId except) {
    return rows.values().stream()
        .anyMatch(s ->
            s.ownerId().equals(owner)
                && s.name().normalized().equals(normalizedName)
                && !s.id().equals(except));
  }

  @Override
  public void save(SavedSearch search) {
    countSave();
    rows.put(search.id(), search);
  }

  @Override
  public void delete(SavedSearchId id) {
    rows.remove(id);
  }

  @Override
  public int deleteByOwner(JobSeekerId owner) {
    int before = rows.size();
    Map<SavedSearchId, SavedSearch> kept = new LinkedHashMap<>();
    rows.forEach((k, v) -> {
      if (!v.ownerId().equals(owner)) {
        kept.put(k, v);
      }
    });
    rows = kept;
    return before - rows.size();
  }

  @Override
  public int setAlertsSuspendedByOwner(JobSeekerId owner, boolean suspended) {
    List<SavedSearch> own = findByOwner(owner);
    own.forEach(s -> {
      if (suspended) {
        s.suspendAlerts();
      } else {
        s.resumeAlerts();
      }
    });
    return own.size();
  }

  public int size() {
    return rows.size();
  }
}
