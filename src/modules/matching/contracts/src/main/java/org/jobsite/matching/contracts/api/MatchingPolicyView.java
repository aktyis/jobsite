package org.jobsite.matching.contracts.api;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.Map;
import org.jobsite.buildingblocks.sharedkernel.AdminId;

/**
 * One version of the matching policy.
 *
 * @param version policy version, starting at 1
 * @param status the version status
 * @param weights weight per criterion name
 * @param threshold the match threshold
 * @param shortlistSize maximum shortlist size
 * @param changedBy {@code null} for the seed version 1
 * @param changedAt when the version was created
 * @param reason the reason given for the change
 * @param rolledBackFromVersion nullable; the version active before a rollback
 */
public record MatchingPolicyView(
    int version,
    String status,
    Map<String, BigDecimal> weights,
    int threshold,
    int shortlistSize,
    AdminId changedBy,
    Instant changedAt,
    String reason,
    Integer rolledBackFromVersion) {}
