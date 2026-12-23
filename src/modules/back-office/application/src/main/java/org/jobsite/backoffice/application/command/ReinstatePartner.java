package org.jobsite.backoffice.application.command;

import org.jobsite.backoffice.domain.model.CompositeAdminActionResult;
import org.jobsite.buildingblocks.application.Command;
import org.jobsite.buildingblocks.sharedkernel.Actor;
import org.jobsite.buildingblocks.sharedkernel.PartnerId;

/** Reinstates a partner. */
public record ReinstatePartner(PartnerId partnerId, Actor actor)
    implements Command<CompositeAdminActionResult> {}
