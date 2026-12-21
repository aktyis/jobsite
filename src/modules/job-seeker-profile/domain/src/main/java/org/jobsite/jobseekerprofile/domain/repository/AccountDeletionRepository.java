package org.jobsite.jobseekerprofile.domain.repository;

import java.util.List;
import java.util.Optional;
import org.jobsite.buildingblocks.sharedkernel.JobSeekerId;
import org.jobsite.jobseekerprofile.domain.model.deletion.AccountDeletion;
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
}
