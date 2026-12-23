package org.jobsite.backoffice.application.command;

import java.net.URI;
import org.jobsite.buildingblocks.application.Command;
import org.jobsite.buildingblocks.sharedkernel.Actor;
import org.jobsite.buildingblocks.sharedkernel.DocumentId;
import org.jobsite.buildingblocks.sharedkernel.EmployerId;

/** A short-lived document URL for the officer; BC-14 never stores or logs it. */
public record GetVerificationDocumentUrl(EmployerId employerId, DocumentId documentId, Actor actor)
    implements Command<URI> {}
