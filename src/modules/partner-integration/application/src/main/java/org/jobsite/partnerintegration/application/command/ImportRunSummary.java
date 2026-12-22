package org.jobsite.partnerintegration.application.command;

import java.util.UUID;

/** The 202 answer of an import: the run with its status and counts. */
public record ImportRunSummary(
    UUID importRunId,
    String status,
    boolean ignoreUnchangedHash,
    int totalRows,
    int accepted,
    int rejected,
    int unchanged) {}
