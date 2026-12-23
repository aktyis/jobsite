package org.jobsite.matching.acceptance.support;

import java.util.Comparator;
import java.util.List;
import java.util.Optional;
import org.jobsite.buildingblocks.sharedkernel.EmployerId;
import org.jobsite.buildingblocks.sharedkernel.JobSeekerId;
import org.jobsite.matching.domain.model.TalentPool;
import org.jobsite.matching.domain.model.TalentPoolMember;
import org.jobsite.matching.domain.repository.TalentPoolRepository;

/**
 * Talent pools by employer; {@code findById} of an unknown employer gives an empty, unsaved pool.
 */
public final class InMemoryTalentPoolRepository extends MapStore<EmployerId, TalentPool>
    implements TalentPoolRepository {

  public List<TalentPool> all() {
    return List.copyOf(rows.values());
  }

  @Override
  public TalentPool findById(EmployerId employer) {
    TalentPool pool = rows.get(employer);
    return pool != null ? pool : TalentPool.empty(employer);
  }

  @Override
  public void save(TalentPool pool) {
    rows.put(pool.id(), pool);
    countSave();
  }

  private static boolean has(TalentPool p, JobSeekerId seeker) {
    return p.members().stream().map(TalentPoolMember::jobSeekerId).anyMatch(seeker::equals);
  }

  @Override
  public List<TalentPool> findContaining(JobSeekerId seeker) {
    return rows.values().stream()
        .filter(p -> has(p, seeker))
        .sorted(Comparator.comparing(p -> p.id().value().toString()))
        .toList();
  }

  @Override
  public Optional<TalentPool> findFirstContaining(JobSeekerId seeker) {
    return findContaining(seeker).stream().findFirst();
  }
}
