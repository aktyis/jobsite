package org.jobsite.backoffice.api.dto;

import java.time.Instant;
import java.util.UUID;

/** A document of a verification case. */
public record VerificationDocumentResponse(
    UUID documentId, String type, String fileName, Instant uploadedAt) {}
