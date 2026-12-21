package org.jobsite.employer.application.command;

import java.io.InputStream;
import org.jobsite.buildingblocks.application.Command;
import org.jobsite.buildingblocks.sharedkernel.Actor;
import org.jobsite.buildingblocks.sharedkernel.DocumentId;
import org.jobsite.buildingblocks.sharedkernel.EmployerId;

/** Uploads or replaces the logo (package §10). */
public record SetLogoCommand(
    EmployerId id, String fileName, String contentType, long size, InputStream content, Actor actor)
    implements Command<DocumentId> {}
