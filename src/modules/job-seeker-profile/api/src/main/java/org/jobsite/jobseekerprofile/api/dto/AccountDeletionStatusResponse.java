package org.jobsite.jobseekerprofile.api.dto;

import java.time.Instant;
import java.util.List;

/** State of the seeker's own deletion: {@code REQUESTED} until the process has started. */
public record AccountDeletionStatusResponse(
    String state, List<String> acknowledgedContexts, Instant requestedAt, Instant completedAt) {}
