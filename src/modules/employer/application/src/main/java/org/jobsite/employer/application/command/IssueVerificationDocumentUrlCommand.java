package org.jobsite.employer.application.command;

import java.net.URI;
import org.jobsite.buildingblocks.application.Command;
import org.jobsite.buildingblocks.sharedkernel.DocumentId;
import org.jobsite.buildingblocks.sharedkernel.EmployerId;
import org.jobsite.buildingblocks.sharedkernel.UserAccountId;

/** Signed URL of a document for the officer (Q-BC05-P05). */
public record IssueVerificationDocumentUrlCommand(
    EmployerId employerId, DocumentId documentId, UserAccountId officerId)
    implements Command<URI> {}
