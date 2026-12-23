package org.jobsite.documentlanguage.contracts.api;

import java.io.InputStream;
import java.util.UUID;

/**
 * Input of {@link DocumentStore#store}.
 *
 * @param ownerType kind of owner
 * @param ownerId owner id (job seeker or employer)
 * @param purpose document purpose
 * @param originalFilename original file name
 * @param declaredContentType content type declared by the client (re-detected by BC-03)
 * @param sizeBytes size in bytes
 * @param content the file content
 */
public record StoreDocumentRequest(
    OwnerType ownerType,
    UUID ownerId,
    DocumentPurpose purpose,
    String originalFilename,
    String declaredContentType,
    long sizeBytes,
    InputStream content) {}
