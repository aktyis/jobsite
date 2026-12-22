package org.jobsite.partnerintegration.application.command;

import org.jobsite.buildingblocks.application.Command;
import org.jobsite.buildingblocks.sharedkernel.Actor;
import org.jobsite.buildingblocks.sharedkernel.PartnerId;

/** Activates a DRAFT mapping version; the previous ACTIVE one is retired (AC-BC08-12). */
public record ActivateDataMappingCommand(Actor actor, PartnerId partnerId, int version)
    implements Command<Void> {}
