package org.jobsite.employer.application.command;

import org.jobsite.buildingblocks.application.Command;
import org.jobsite.buildingblocks.sharedkernel.Actor;
import org.jobsite.buildingblocks.sharedkernel.DocumentId;
import org.jobsite.buildingblocks.sharedkernel.EmployerId;

/** Deletes a company document (package §10). */
public record DeleteCompanyDocumentCommand(EmployerId id, DocumentId documentId, Actor actor)
    implements Command<Void> {}
