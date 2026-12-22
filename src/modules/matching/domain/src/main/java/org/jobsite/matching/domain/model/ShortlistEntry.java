package org.jobsite.matching.domain.model;

import java.time.Instant;
import org.jobsite.buildingblocks.domain.ValueObject;
import org.jobsite.buildingblocks.sharedkernel.JobSeekerId;
import org.jobsite.buildingblocks.sharedkernel.UserAccountId;

/** One shortlisted seeker; {@code rankAtGeneration} is null for MANUAL entries. */
public record ShortlistEntry(
    JobSeekerId jobSeekerId,
    EntryOrigin origin,
    Integer rankAtGeneration,
    Instant addedAt,
    UserAccountId addedBy)
    implements ValueObject {}
