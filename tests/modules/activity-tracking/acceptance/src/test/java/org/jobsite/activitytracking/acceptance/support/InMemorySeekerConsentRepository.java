package org.jobsite.activitytracking.acceptance.support;

import java.util.HashMap;
import java.util.Map;
import java.util.Optional;
import org.jobsite.activitytracking.domain.model.SeekerConsent;
import org.jobsite.activitytracking.domain.repository.SeekerConsentRepository;
import org.jobsite.buildingblocks.sharedkernel.JobSeekerId;

/** In-memory {@link SeekerConsentRepository}: one row per seeker, upsert semantics. */
public final class InMemorySeekerConsentRepository implements SeekerConsentRepository {

  private final Map<JobSeekerId, SeekerConsent> rows = new HashMap<>();

  @Override
  public synchronized Optional<SeekerConsent> find(JobSeekerId id) {
    return Optional.ofNullable(rows.get(id));
  }

  @Override
  public synchronized void save(SeekerConsent consent) {
    rows.put(consent.jobSeekerId(), consent);
  }

  @Override
  public synchronized void delete(JobSeekerId id) {
    rows.remove(id);
  }

  public synchronized int size() {
    return rows.size();
  }
}
