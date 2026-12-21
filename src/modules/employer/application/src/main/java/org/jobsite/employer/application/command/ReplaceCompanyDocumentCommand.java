package org.jobsite.employer.application.command;

import java.io.InputStream;
import org.jobsite.buildingblocks.application.Command;
import org.jobsite.buildingblocks.sharedkernel.Actor;
import org.jobsite.buildingblocks.sharedkernel.DocumentId;
import org.jobsite.buildingblocks.sharedkernel.EmployerId;

/** Replaces a company document (package §10). */
public record ReplaceCompanyDocumentCommand(
    EmployerId id,
    DocumentId old,
    String fileName,
    String contentType,
    long size,
    InputStream content,
    Actor actor)
    implements Command<DocumentId> {}
