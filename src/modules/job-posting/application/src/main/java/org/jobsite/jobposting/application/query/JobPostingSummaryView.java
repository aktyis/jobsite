package org.jobsite.jobposting.application.query;

import java.time.Instant;
import java.time.LocalDate;
import java.util.UUID;

public record JobPostingSummaryView(
    UUID id,
    String title,
    String status,
    String sourceType,
    LocalDate deadline,
    Instant publishedAt,
    boolean hasFlaggedCodes) {}
