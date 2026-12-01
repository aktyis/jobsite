package org.jobsite.employer.contracts.api;

import java.time.Instant;
import org.jobsite.buildingblocks.sharedkernel.DocumentId;

/**
 * A company document in a {@link VerificationCaseView} (package §9.3).
 *
 * @param documentId the document
 * @param type document type
 * @param displayName display name
 * @param uploadedAt upload time
 */
public record CompanyDocumentView(
    DocumentId documentId, String type, String displayName, Instant uploadedAt) {}
