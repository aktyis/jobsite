package org.jobsite.backoffice.application.query;

import java.time.Instant;
import org.jobsite.backoffice.domain.model.QueueState;
import org.jobsite.buildingblocks.sharedkernel.AdminId;
import org.jobsite.buildingblocks.sharedkernel.EmployerId;

/** One queue row. */
public record VerificationQueueItem(
    EmployerId employerId,
    String reason,
    QueueState state,
    Instant enqueuedAt,
    AdminId lastOfficerId,
    Instant lastActionAt) {}
