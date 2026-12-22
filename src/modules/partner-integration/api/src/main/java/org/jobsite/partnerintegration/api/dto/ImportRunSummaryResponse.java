package org.jobsite.partnerintegration.api.dto;

import java.util.UUID;

/** 202 answer of POST /partners/{id}/imports. */
public record ImportRunSummaryResponse(
    UUID importRunId,
    String status,
    boolean ignoreUnchangedHash,
    int totalRows,
    int accepted,
    int rejected,
    int unchanged) {}
