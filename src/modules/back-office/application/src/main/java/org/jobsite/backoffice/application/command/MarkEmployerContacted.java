package org.jobsite.backoffice.application.command;

import org.jobsite.backoffice.domain.model.CompositeAdminActionResult;
import org.jobsite.buildingblocks.application.Command;
import org.jobsite.buildingblocks.sharedkernel.Actor;
import org.jobsite.buildingblocks.sharedkernel.EmployerId;

/** Officer marks the employer contacted; the note goes to BC-05 only. */
public record MarkEmployerContacted(EmployerId employerId, String note, Actor actor)
    implements Command<CompositeAdminActionResult> {}
