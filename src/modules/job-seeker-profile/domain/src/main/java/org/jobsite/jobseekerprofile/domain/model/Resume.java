package org.jobsite.jobseekerprofile.domain.model;

import java.time.Instant;
import org.jobsite.buildingblocks.sharedkernel.DocumentId;

/** An uploaded CV; only one is current (INV-BC04-12), replaced ones are kept (Q-BC04-PL-07). */
public record Resume(
    ResumeId id,
    DocumentId documentId,
    ResumeFileType fileType,
    Instant uploadedAt,
    boolean current) {

  Resume replaced() {
    return new Resume(id, documentId, fileType, uploadedAt, false);
  }
}
