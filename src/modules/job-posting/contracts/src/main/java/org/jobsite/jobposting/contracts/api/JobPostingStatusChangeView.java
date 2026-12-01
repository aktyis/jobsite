package org.jobsite.jobposting.contracts.api;

import java.time.Instant;
import java.util.UUID;

/**
 * One status transition of a posting (package §9.3).
 *
 * @param sequence order of the transition, starting at 1
 * @param fromStatus previous status, {@code null} for the first entry
 * @param toStatus new status
 * @param at transition time
 * @param actorType {@code EMPLOYER}, {@code SYSTEM}, {@code ADMIN} or {@code PARTNER_IMPORT}
 * @param actorId acting user or admin, may be {@code null}
 * @param reason reason, may be {@code null}
 */
public record JobPostingStatusChangeView(
    int sequence,
    String fromStatus,
    String toStatus,
    Instant at,
    String actorType,
    UUID actorId,
    String reason) {}
