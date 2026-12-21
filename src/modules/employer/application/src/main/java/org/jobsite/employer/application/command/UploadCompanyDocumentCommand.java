package org.jobsite.employer.application.command;

import java.io.InputStream;
import org.jobsite.buildingblocks.application.Command;
import org.jobsite.buildingblocks.sharedkernel.Actor;
import org.jobsite.buildingblocks.sharedkernel.DocumentId;
import org.jobsite.buildingblocks.sharedkernel.EmployerId;
import org.jobsite.employer.domain.model.CompanyDocumentType;

/** Uploads a company document (package §10). */
public record UploadCompanyDocumentCommand(
    EmployerId id,
    CompanyDocumentType type,
    String displayName,
    String contentType,
    long size,
    InputStream content,
    Actor actor)
    implements Command<DocumentId> {}
