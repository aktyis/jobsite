package org.jobsite.jobseekerprofile.acceptance.support;

import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import org.jobsite.buildingblocks.sharedkernel.JobSeekerId;
import org.jobsite.jobseekerprofile.domain.model.deletion.AccountDeletion;
import org.jobsite.jobseekerprofile.domain.model.deletion.AccountDeletionState;
import org.jobsite.jobseekerprofile.domain.repository.AccountDeletionRepository;

/**
 * In-memory {@link AccountDeletionRepository} (one row per {@code jobSeekerId}, package §11 {@code
 * account_deletion}). {@code state == null} in {@link #search} / {@link #count} means "every
 * process that is not {@code COMPLETED}" (package §10 {@code ListAccountDeletions}); results are
 * ordered by {@code requestedAt}.
 */
public final class InMemoryAccountDeletionRepository implements AccountDeletionRepository {

  private final Map<JobSeekerId, AccountDeletion> rows = new LinkedHashMap<>();

  @Override
  public synchronized Optional<AccountDeletion> findById(JobSeekerId jobSeekerId) {
    return Optional.ofNullable(rows.get(jobSeekerId));
  }

  @Override
  public synchronized void save(AccountDeletion deletion) {
    Objects.requireNonNull(deletion, "deletion");
    rows.put(deletion.jobSeekerId(), deletion);
  }

  @Override
  public synchronized List<AccountDeletion> search(AccountDeletionState state, int page, int size) {
    List<AccountDeletion> matching =
        rows.values().stream()
            .filter(d -> matches(d, state))
            .sorted(Comparator.comparing(AccountDeletion::requestedAt))
            .toList();
    int from = Math.min(page * size, matching.size());
    int to = Math.min(from + size, matching.size());
    return List.copyOf(matching.subList(from, to));
  }

  @Override
  public synchronized long count(AccountDeletionState state) {
    return rows.values().stream().filter(d -> matches(d, state)).count();
  }

  private static boolean matches(AccountDeletion d, AccountDeletionState state) {
    return state == null ? d.state() != AccountDeletionState.COMPLETED : d.state() == state;
  }

  public synchronized int size() {
    return rows.size();
  }
}
