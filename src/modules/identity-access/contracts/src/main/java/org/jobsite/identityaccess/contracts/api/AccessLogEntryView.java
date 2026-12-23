package org.jobsite.identityaccess.contracts.api;

import java.time.Instant;
import java.util.UUID;
import org.jobsite.buildingblocks.sharedkernel.UserAccountId;

/**
 * One access-log entry.
 *
 * @param entryId entry id
 * @param occurredAt time
 * @param eventType access event type name
 * @param userAccountId affected account; may be {@code null}
 * @param actorId acting admin or owner; {@code null} for SYSTEM
 * @param sourceIp source IP; may be {@code null}
 * @param outcome {@code SUCCESS} or {@code FAILURE}
 * @param detailCode error code; may be {@code null}
 */
public record AccessLogEntryView(
    UUID entryId,
    Instant occurredAt,
    String eventType,
    UserAccountId userAccountId,
    UserAccountId actorId,
    String sourceIp,
    String outcome,
    String detailCode) {}
