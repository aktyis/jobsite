package org.jobsite.employer.api.dto;

import java.time.Instant;
import java.util.UUID;

/** A company document. */
public record CompanyDocumentResponse(
    UUID documentId, String type, String displayName, Instant uploadedAt) {}
