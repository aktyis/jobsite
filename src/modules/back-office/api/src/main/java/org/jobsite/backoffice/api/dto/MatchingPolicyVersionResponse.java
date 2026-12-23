package org.jobsite.backoffice.api.dto;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.Map;

/** One version of the matching policy. */
public record MatchingPolicyVersionResponse(
    int version,
    String status,
    Map<String, BigDecimal> weights,
    int threshold,
    String reason,
    Instant at) {}
