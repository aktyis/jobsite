package org.jobsite.applicationtracking.application.command;

import org.jobsite.applicationtracking.application.query.EmployerApplicationDetail;
import org.jobsite.applicationtracking.domain.model.ApplicationId;
import org.jobsite.buildingblocks.application.Command;
import org.jobsite.buildingblocks.sharedkernel.Actor;

/** An employer member opens an application (SUBMITTED becomes VIEWED). */
public record OpenApplication(ApplicationId applicationId, Actor actor)
    implements Command<EmployerApplicationDetail> {}
