package org.jobsite.documentlanguage.application.command;

import java.time.Duration;
import java.util.Objects;
import org.jobsite.buildingblocks.application.Command;
import org.jobsite.buildingblocks.sharedkernel.DocumentId;
import org.jobsite.documentlanguage.contracts.api.SignedUrlView;

/**
 * Issue a signed URL for a reader the caller has already authorized (package §10, BC03-Q06).
 *
 * @param documentId the document
 * @param ttl requested lifetime; {@code null} = default (5 min), capped at 15 min
 */
public record IssueSignedUrl(DocumentId documentId, Duration ttl)
    implements Command<SignedUrlView> {

  public IssueSignedUrl {
    Objects.requireNonNull(documentId, "documentId");
  }
}
