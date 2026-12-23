package org.jobsite.applicationtracking.application.command;

import org.jobsite.applicationtracking.domain.model.ApplicationId;
import org.jobsite.applicationtracking.domain.model.ClosureReason;
import org.jobsite.buildingblocks.application.Command;

/** The closure worker closes one application. */
public record CloseApplication(ApplicationId applicationId, ClosureReason reason)
    implements Command<Void> {}
