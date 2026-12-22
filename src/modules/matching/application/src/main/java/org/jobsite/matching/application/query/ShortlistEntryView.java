package org.jobsite.matching.application.query;

import java.time.Instant;
import org.jobsite.buildingblocks.sharedkernel.JobSeekerId;
import org.jobsite.matching.domain.model.EntryOrigin;

/** One entry of a shortlist as the employer sees it. */
public record ShortlistEntryView(
    JobSeekerId jobSeekerId,
    EntryOrigin origin,
    Integer rankAtGeneration,
    Instant addedAt,
    CandidateCardView card) {}
