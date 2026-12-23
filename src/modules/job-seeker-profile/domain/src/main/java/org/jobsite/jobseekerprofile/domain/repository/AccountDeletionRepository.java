package org.jobsite.jobseekerprofile.domain.repository;

import java.util.Comparator;
import java.util.List;
import java.util.Optional;
import org.jobsite.buildingblocks.sharedkernel.JobSeekerId;
import org.jobsite.jobseekerprofile.domain.model.deletion.AccountDeletion;
import org.jobsite.jobseekerprofile.domain.model.deletion.AccountDeletionRef;
import org.jobsite.jobseekerprofile.domain.model.deletion.AccountDeletionState;

/** AccountDeletion process rows (package §11). */
public interface AccountDeletionRepository {

  Optional<AccountDeletion> findById(JobSeekerId jobSeekerId);

  /**
   * Loads the process for a change and holds its row lock until the transaction ends
   * (P3-BC04-T-ACKRACE): acks from different modules on different instances are serialised, so the
   * COMPLETED transition and #53 happen exactly once. In-memory stores need no lock.
   */
  default Optional<AccountDeletion> findByIdForUpdate(JobSeekerId jobSeekerId) {
    return findById(jobSeekerId);
  }

  void save(AccountDeletion deletion);

  /** Processes in the state ({@code null} = all but COMPLETED), oldest request first. */
  List<AccountDeletion> search(AccountDeletionState state, int page, int size);

  long count(AccountDeletionState state);

  /**
   * Keyset page of the processes that are not COMPLETED, ordered by {@code jobSeekerId} (stable
   * while acks change states during a run; code review S5). {@code after} is exclusive; null starts
   * at the beginning.
   */
  default List<AccountDeletionRef> findOpen(JobSeekerId after, int limit) {
    return keyset(search(null, 0, Integer.MAX_VALUE), after, limit);
  }

  /**
   * Keyset page of COMPLETED processes whose seeker may still be DELETION_REQUESTED: the
   * MarkJobSeekerDeleted backstop (Saga F-2). The persistent implementation returns exactly those
   * (one join), so the evidence rows kept forever are not reloaded every run (code review S1).
   */
  default List<AccountDeletionRef> findCompletedAwaitingPurge(JobSeekerId after, int limit) {
    return keyset(search(AccountDeletionState.COMPLETED, 0, Integer.MAX_VALUE), after, limit);
  }

  private static List<AccountDeletionRef> keyset(
      List<AccountDeletion> rows, JobSeekerId after, int limit) {
    return rows.stream()
        .map(AccountDeletionRef::from)
        .filter(r -> after == null || r.jobSeekerId().value().compareTo(after.value()) > 0)
        .sorted(Comparator.comparing(r -> r.jobSeekerId().value()))
        .limit(limit)
        .toList();
  }
}
