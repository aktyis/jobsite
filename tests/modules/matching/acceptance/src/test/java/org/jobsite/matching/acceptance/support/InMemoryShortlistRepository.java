package org.jobsite.matching.acceptance.support;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Optional;
import org.jobsite.buildingblocks.sharedkernel.EmployerId;
import org.jobsite.buildingblocks.sharedkernel.JobPostingId;
import org.jobsite.buildingblocks.sharedkernel.JobSeekerId;
import org.jobsite.matching.domain.model.Shortlist;
import org.jobsite.matching.domain.model.ShortlistEntry;
import org.jobsite.matching.domain.repository.ShortlistRepository;

/**
 * Shortlists by job. Seam TS-8: {@code findContaining} = entries OR manually-removed marks (the
 * purge scope); {@code findFirstContaining} = entries only (the cleanup scope), both ordered by job
 * id ascending.
 */
public final class InMemoryShortlistRepository extends MapStore<JobPostingId, Shortlist>
    implements ShortlistRepository {

  public Optional<Shortlist> get(JobPostingId job) {
    return Optional.ofNullable(rows.get(job));
  }

  public List<Shortlist> all() {
    return List.copyOf(rows.values());
  }

  @Override
  public Optional<Shortlist> findById(JobPostingId job) {
    return get(job);
  }

  @Override
  public void save(Shortlist shortlist) {
    rows.put(shortlist.id(), shortlist);
    countSave();
  }

  private static boolean inEntries(Shortlist s, JobSeekerId seeker) {
    return s.entries().stream().map(ShortlistEntry::jobSeekerId).anyMatch(seeker::equals);
  }

  private List<Shortlist> sorted(List<Shortlist> l) {
    List<Shortlist> out = new ArrayList<>(l);
    out.sort(Comparator.comparing(s -> s.id().value().toString()));
    return out;
  }

  @Override
  public List<Shortlist> findContaining(JobSeekerId seeker) {
    return sorted(
        rows.values().stream()
            .filter(s -> inEntries(s, seeker) || s.manuallyRemoved().contains(seeker))
            .toList());
  }

  @Override
  public Optional<Shortlist> findFirstContaining(JobSeekerId seeker) {
    return sorted(rows.values().stream().filter(s -> inEntries(s, seeker)).toList()).stream()
        .findFirst();
  }

  @Override
  public List<Shortlist> findByEmployer(EmployerId employer) {
    return sorted(rows.values().stream().filter(s -> s.employerId().equals(employer)).toList());
  }
}
