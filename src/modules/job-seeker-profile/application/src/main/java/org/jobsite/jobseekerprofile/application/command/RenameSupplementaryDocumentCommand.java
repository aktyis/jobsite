package org.jobsite.jobseekerprofile.application.command;

import org.jobsite.buildingblocks.application.Command;
import org.jobsite.buildingblocks.sharedkernel.DocumentId;
import org.jobsite.buildingblocks.sharedkernel.JobSeekerId;

/** Renames a supplementary document. */
public record RenameSupplementaryDocumentCommand(
    JobSeekerId jobSeekerId, DocumentId documentId, String displayName) implements Command<Void> {}
