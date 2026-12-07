package org.jobsite.documentlanguage.application.command;

import java.util.Objects;
import java.util.UUID;
import org.jobsite.buildingblocks.application.Command;
import org.jobsite.buildingblocks.sharedkernel.JobSeekerId;

/**
 * Purge all documents of a seeker (package §10, UC4); runs inside the #8 inbox transaction.
 *
 * @param jobSeekerId the seeker
 * @param causationEventId the #8 event id
 */
public record PurgeSeekerDocumentsCommand(JobSeekerId jobSeekerId, UUID causationEventId)
    implements Command<Integer> {

  public PurgeSeekerDocumentsCommand {
    Objects.requireNonNull(jobSeekerId, "jobSeekerId");
    Objects.requireNonNull(causationEventId, "causationEventId");
  }
}
