package org.jobsite.jobseekerprofile.application.command;

import java.net.URI;
import java.time.Duration;
import org.jobsite.buildingblocks.application.Command;
import org.jobsite.buildingblocks.sharedkernel.Actor;
import org.jobsite.buildingblocks.sharedkernel.DocumentId;
import org.jobsite.buildingblocks.sharedkernel.JobSeekerId;

/**
 * A 5-minute signed URL of a supplementary document (package query GetSupplementaryDocumentUrl, as
 * a state-free command: K-42).
 */
public record IssueSupplementaryDocumentUrlCommand(
    JobSeekerId owner, DocumentId documentId, Actor requester) implements Command<URI> {

  /** Lifetime of an issued URL (US-18). */
  public static final Duration TTL = Duration.ofMinutes(5);
}
