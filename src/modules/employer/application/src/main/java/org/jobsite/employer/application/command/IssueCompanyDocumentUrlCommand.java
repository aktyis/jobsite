package org.jobsite.employer.application.command;

import java.net.URI;
import org.jobsite.buildingblocks.application.Command;
import org.jobsite.buildingblocks.sharedkernel.Actor;
import org.jobsite.buildingblocks.sharedkernel.DocumentId;
import org.jobsite.buildingblocks.sharedkernel.EmployerId;

/** Signed URL of a company document; a command because BC-03 signedUrl is one (Q-BC05-P05). */
public record IssueCompanyDocumentUrlCommand(EmployerId id, DocumentId documentId, Actor actor)
    implements Command<URI> {}
