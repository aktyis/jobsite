package org.jobsite.matching.acceptance.support;

import java.util.Collection;
import java.util.Comparator;
import java.util.List;
import java.util.Optional;
import org.jobsite.buildingblocks.sharedkernel.JobSeekerId;
import org.jobsite.matching.domain.model.SeekerMatchingView;
import org.jobsite.matching.domain.repository.SeekerMatchingViewRepository;

/** Seeker projections; keyset paging in UUID text order ({@code after} null = from the start). */
public final class InMemorySeekerMatchingViewRepository
    extends MapStore<JobSeekerId, SeekerMatchingView> implements SeekerMatchingViewRepository {

  public List<SeekerMatchingView> all() {
    return List.copyOf(rows.values());
  }

  public boolean has(JobSeekerId seeker) {
    return rows.containsKey(seeker);
  }

  @Override
  public Optional<SeekerMatchingView> findById(JobSeekerId seeker) {
    return Optional.ofNullable(rows.get(seeker));
  }

  @Override
  public List<SeekerMatchingView> findByIds(Collection<JobSeekerId> seekers) {
    return seekers.stream().map(rows::get).filter(java.util.Objects::nonNull).toList();
  }

  @Override
  public void save(SeekerMatchingView view) {
    rows.put(view.jobSeekerId(), view);
    countSave();
  }

  private static String key(JobSeekerId id) {
    return id.value().toString();
  }

  private java.util.stream.Stream<SeekerMatchingView> ordered(JobSeekerId after) {
    return rows.values().stream()
        .filter(v -> after == null || key(v.jobSeekerId()).compareTo(key(after)) > 0)
        .sorted(Comparator.comparing(v -> key(v.jobSeekerId())));
  }

  @Override
  public List<SeekerMatchingView> findActiveWithProfile(JobSeekerId after, int limit) {
    return ordered(after).filter(v -> v.active() && v.profile() != null).limit(limit).toList();
  }

  @Override
  public List<JobSeekerId> findAllIds(JobSeekerId after, int limit) {
    return ordered(after).map(SeekerMatchingView::jobSeekerId).limit(limit).toList();
  }

  @Override
  public int delete(JobSeekerId seeker) {
    return rows.remove(seeker) == null ? 0 : 1;
  }
}
