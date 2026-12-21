package org.jobsite.jobseekerprofile.application.query;

import java.time.Instant;
import java.util.Set;
import org.jobsite.jobseekerprofile.contracts.events.PurgeContext;
import org.jobsite.jobseekerprofile.domain.model.deletion.AccountDeletionState;

/** The seeker's view of the deletion process. */
public record AccountDeletionStatusDto(
    AccountDeletionState state,
    Set<PurgeContext> acknowledgedContexts,
    Instant requestedAt,
    Instant completedAt) {}
