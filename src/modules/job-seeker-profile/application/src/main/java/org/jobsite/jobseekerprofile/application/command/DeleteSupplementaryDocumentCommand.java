package org.jobsite.jobseekerprofile.application.command;

import org.jobsite.buildingblocks.application.Command;
import org.jobsite.buildingblocks.sharedkernel.DocumentId;
import org.jobsite.buildingblocks.sharedkernel.JobSeekerId;

/** Deletes a supplementary document. */
public record DeleteSupplementaryDocumentCommand(JobSeekerId jobSeekerId, DocumentId documentId)
    implements Command<Void> {}
