package org.jobsite.backoffice.domain.repository;

import java.util.List;
import java.util.Optional;
import org.jobsite.backoffice.domain.model.ModerationCase;
import org.jobsite.backoffice.domain.model.ModerationCaseId;
import org.jobsite.buildingblocks.sharedkernel.JobPostingId;

/** Store of moderation cases. */
public interface ModerationCaseRepository {

  void save(ModerationCase moderationCase);

  Optional<ModerationCase> findById(ModerationCaseId id);

  /** Newest decision first. */
  List<ModerationCase> findByJobPosting(JobPostingId jobPostingId);
}
