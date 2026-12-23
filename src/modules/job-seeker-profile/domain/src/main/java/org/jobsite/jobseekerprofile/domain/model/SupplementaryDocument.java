package org.jobsite.jobseekerprofile.domain.model;

import java.time.Instant;
import org.jobsite.buildingblocks.sharedkernel.DocumentId;

/** A certificate or similar file (US-18). */
public record SupplementaryDocument(
    DocumentId documentId, String displayName, Instant uploadedAt) {}
