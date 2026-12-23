package org.jobsite.backoffice.domain.port;

import java.util.List;
import java.util.Optional;
import java.util.Set;
import org.jobsite.backoffice.domain.model.ModerationReasonCode;
import org.jobsite.backoffice.domain.model.PagedItems;
import org.jobsite.backoffice.domain.model.PostingStatusChange;
import org.jobsite.backoffice.domain.model.PostingSummary;
import org.jobsite.buildingblocks.domain.Result;
import org.jobsite.buildingblocks.sharedkernel.AdminId;
import org.jobsite.buildingblocks.sharedkernel.JobPostingId;

/** BC-07 moderation operations and reads. */
public interface JobPostingModerationPort {

  Result<Void> suspend(
      JobPostingId id, AdminId admin, ModerationReasonCode reasonCode, String note);

  Result<Void> reinstate(JobPostingId id, AdminId admin);

  Result<Void> remove(JobPostingId id, AdminId admin, String reason);

  Result<Optional<PostingSummary>> findPosting(JobPostingId id);

  Result<PagedItems<PostingSummary>> listPostings(Set<String> statuses, int page, int size);

  Result<List<PostingStatusChange>> statusHistory(JobPostingId id);
}
