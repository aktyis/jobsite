package org.jobsite.matching.application.query;

import java.time.Instant;
import java.util.List;
import org.jobsite.buildingblocks.sharedkernel.JobPostingId;

/** A shortlist as the employer sees it. */
public record ShortlistView(
    JobPostingId jobPostingId,
    Instant generatedAt,
    Integer policyVersion,
    boolean activeView,
    List<ShortlistEntryView> entries) {}
