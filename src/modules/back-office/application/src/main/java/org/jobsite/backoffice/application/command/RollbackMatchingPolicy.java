package org.jobsite.backoffice.application.command;

import org.jobsite.backoffice.domain.model.CompositeAdminActionResult;
import org.jobsite.buildingblocks.application.Command;
import org.jobsite.buildingblocks.sharedkernel.Actor;

/** Rolls the matching policy back to a version. */
public record RollbackMatchingPolicy(int toVersion, String reason, Actor actor)
    implements Command<CompositeAdminActionResult> {}
