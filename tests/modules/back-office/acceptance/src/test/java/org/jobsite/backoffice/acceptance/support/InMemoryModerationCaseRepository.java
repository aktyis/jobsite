package org.jobsite.backoffice.acceptance.support;

import java.util.Comparator;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.jobsite.backoffice.domain.model.ModerationCase;
import org.jobsite.backoffice.domain.model.ModerationCaseId;
import org.jobsite.backoffice.domain.repository.ModerationCaseRepository;
import org.jobsite.buildingblocks.sharedkernel.JobPostingId;

/** In-memory {@code moderation_case}. */
public final class InMemoryModerationCaseRepository extends MapStore<UUID, ModerationCase>
    implements ModerationCaseRepository {

  @Override
  public void save(ModerationCase moderationCase) {
    rows.put(moderationCase.id().value(), moderationCase);
    countSave();
  }

  @Override
  public Optional<ModerationCase> findById(ModerationCaseId id) {
    return Optional.ofNullable(rows.get(id.value()));
  }

  @Override
  public List<ModerationCase> findByJobPosting(JobPostingId jobPostingId) {
    return rows.values().stream()
        .filter(c -> c.jobPostingId().equals(jobPostingId))
        .sorted(Comparator.comparing(ModerationCase::decidedAt).reversed())
        .toList();
  }

  public List<ModerationCase> all() {
    return List.copyOf(rows.values());
  }

  public ModerationCase only() {
    if (rows.size() != 1) {
      throw new AssertionError("expected exactly one moderation case but found " + rows.size());
    }
    return rows.values().iterator().next();
  }
}
