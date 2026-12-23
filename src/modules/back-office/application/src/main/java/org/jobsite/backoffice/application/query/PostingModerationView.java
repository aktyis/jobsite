package org.jobsite.backoffice.application.query;

import java.util.List;
import org.jobsite.backoffice.domain.model.PostingStatusChange;
import org.jobsite.buildingblocks.sharedkernel.JobPostingId;

/** Posting status history and cases. */
public record PostingModerationView(
    JobPostingId jobPostingId,
    List<PostingStatusChange> statusHistory,
    List<ModerationCaseView> cases) {}
