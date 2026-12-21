package org.jobsite.employer.application.command;

import org.jobsite.buildingblocks.sharedkernel.Actor;
import org.jobsite.buildingblocks.sharedkernel.DocumentId;
import org.jobsite.buildingblocks.sharedkernel.EmployerId;
import org.jobsite.buildingblocks.application.Command;

/** Removes a company image (package §10). */
public record RemoveCompanyImageCommand(EmployerId id, DocumentId documentId, Actor actor) implements Command<Void> {}
