package org.jobsite.jobseekerprofile.application.process;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import org.jobsite.buildingblocks.sharedkernel.JobSeekerId;
import org.jobsite.jobseekerprofile.domain.model.deletion.AccountDeletion;
import org.jobsite.jobseekerprofile.domain.model.deletion.AccountDeletionState;
import org.jobsite.jobseekerprofile.domain.repository.AccountDeletionRepository;

/** Stores processes by reference and counts saves. */
final class InMemoryDeletions implements AccountDeletionRepository {

  final Map<JobSeekerId, AccountDeletion> rows = new HashMap<>();
  int saves;

  @Override
  public Optional<AccountDeletion> findById(JobSeekerId id) {
    return Optional.ofNullable(rows.get(id));
  }

  @Override
  public void save(AccountDeletion deletion) {
    saves++;
    rows.put(deletion.jobSeekerId(), deletion);
  }

  @Override
  public List<AccountDeletion> search(AccountDeletionState state, int page, int size) {
    return rows.values().stream()
        .filter(
            d -> state == null ? d.state() != AccountDeletionState.COMPLETED : d.state() == state)
        .toList();
  }

  @Override
  public long count(AccountDeletionState state) {
    return search(state, 0, Integer.MAX_VALUE).size();
  }
}
