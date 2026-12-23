package org.jobsite.applicationtracking.api.dto;

import com.fasterxml.jackson.databind.JsonNode;
import java.time.Instant;
import java.util.List;
import java.util.UUID;

/**
 * The employer's view of an opened application: the frozen confirmed profile as a JSON object and a
 * short-lived CV link; no name, email or mobile (INV-BC13-14, G-XQ-33).
 */
public record EmployerApplicationDetailResponse(
    UUID applicationId,
    UUID jobPostingId,
    String jobTitle,
    UUID jobSeekerId,
    String status,
    Instant submittedAt,
    JsonNode profileSnapshot,
    String resumeUrl,
    List<StatusChangeResponse> history) {}
