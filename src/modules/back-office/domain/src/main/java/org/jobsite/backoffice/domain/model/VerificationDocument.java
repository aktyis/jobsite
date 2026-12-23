package org.jobsite.backoffice.domain.model;

import java.time.Instant;
import org.jobsite.buildingblocks.sharedkernel.DocumentId;

/** A document of an open verification case; no file content, no URL. */
public record VerificationDocument(
    DocumentId documentId, String type, String fileName, Instant uploadedAt) {}
