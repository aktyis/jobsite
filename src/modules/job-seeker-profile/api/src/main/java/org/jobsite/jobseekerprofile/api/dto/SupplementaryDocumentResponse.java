package org.jobsite.jobseekerprofile.api.dto;

import java.time.Instant;
import java.util.UUID;

/** A supplementary document of the seeker. */
public record SupplementaryDocumentResponse(
    UUID documentId, String displayName, Instant uploadedAt) {}
