package org.jobsite.jobseekerprofile.application.command;

import java.io.InputStream;
import org.jobsite.buildingblocks.application.Command;
import org.jobsite.buildingblocks.sharedkernel.DocumentId;
import org.jobsite.buildingblocks.sharedkernel.JobSeekerId;

/** Uploads a supplementary document (US-18). */
public record AddSupplementaryDocumentCommand(
    JobSeekerId jobSeekerId,
    String displayName,
    String contentType,
    long sizeBytes,
    InputStream content)
    implements Command<DocumentId> {}
