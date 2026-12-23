package org.jobsite.jobseekerprofile.application.query;

import java.time.Instant;
import java.util.Set;
import org.jobsite.buildingblocks.sharedkernel.JobSeekerId;
import org.jobsite.jobseekerprofile.contracts.events.PurgeContext;
import org.jobsite.jobseekerprofile.domain.model.deletion.AccountDeletionState;

/** One deletion process for the back office; ids only, no personal data (SAGA-AD-4). */
public record AccountDeletionAdminDto(
    JobSeekerId jobSeekerId,
    AccountDeletionState state,
    Instant requestedAt,
    Instant deadlineAt,
    Instant legalDeadlineAt,
    Set<PurgeContext> acknowledgedContexts,
    Set<PurgeContext> missingContexts,
    int retryCount,
    Instant lastRetryAt,
    Instant escalatedAt) {}
