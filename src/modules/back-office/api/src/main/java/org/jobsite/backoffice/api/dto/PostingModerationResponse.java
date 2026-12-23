package org.jobsite.backoffice.api.dto;

import java.util.List;
import java.util.UUID;

/** Status history and cases of a posting. */
public record PostingModerationResponse(
    UUID jobPostingId,
    List<PostingStatusChangeResponse> statusHistory,
    List<ModerationCaseDetailResponse> cases) {}
