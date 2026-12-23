package org.jobsite.jobdiscovery.application.testkit;

import java.time.Instant;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import org.jobsite.buildingblocks.sharedkernel.JobPostingId;
import org.jobsite.buildingblocks.sharedkernel.JobSeekerId;
import org.jobsite.jobdiscovery.domain.model.SavedSearchId;
import org.jobsite.jobdiscovery.domain.repository.SavedSearchMatchRepository;

/** In-memory {@code saved_search_match} rows keyed by (saved search, job). */
public final class InMemorySavedSearchMatchRepository
    extends MapStore<List<Object>, InMemorySavedSearchMatchRepository.Row>
    implements SavedSearchMatchRepository {

  /** One row. */
  public record Row(
      SavedSearchId search, JobPostingId job, JobSeekerId seeker, Instant matchedAt) {}

  @Override
  public boolean insertIfAbsent(
      SavedSearchId search, JobPostingId job, JobSeekerId seeker, Instant matchedAt) {
    List<Object> key = List.of(search, job);
    if (rows.containsKey(key)) {
      return false;
    }
    countSave();
    rows.put(key, new Row(search, job, seeker, matchedAt));
    return true;
  }

  @Override
  public int deleteBySeeker(JobSeekerId seeker) {
    int before = rows.size();
    Map<List<Object>, Row> kept = new LinkedHashMap<>();
    rows.forEach((k, v) -> {
      if (!v.seeker().equals(seeker)) {
        kept.put(k, v);
      }
    });
    rows = kept;
    return before - rows.size();
  }

  public int size() {
    return rows.size();
  }

  public long countFor(JobSeekerId seeker) {
    return rows.values().stream().filter(r -> r.seeker().equals(seeker)).count();
  }

  public boolean has(SavedSearchId search, JobPostingId job) {
    return rows.containsKey(List.of(search, job));
  }
}
