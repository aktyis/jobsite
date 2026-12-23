package org.jobsite.documentlanguage.contracts.api;

import java.time.Instant;
import java.util.UUID;
import org.jobsite.buildingblocks.sharedkernel.DocumentId;

/**
 * A stored document.
 *
 * @param documentId document id
 * @param ownerType kind of owner
 * @param ownerId owner id
 * @param purpose document purpose
 * @param originalFilename original file name
 * @param contentType detected content type
 * @param sizeBytes size in bytes
 * @param uploadedAt upload time
 */
public record StoredDocumentView(
    DocumentId documentId,
    OwnerType ownerType,
    UUID ownerId,
    DocumentPurpose purpose,
    String originalFilename,
    String contentType,
    long sizeBytes,
    Instant uploadedAt) {}
