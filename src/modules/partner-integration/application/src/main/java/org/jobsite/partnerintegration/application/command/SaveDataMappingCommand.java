package org.jobsite.partnerintegration.application.command;

import java.util.Set;
import org.jobsite.buildingblocks.application.Command;
import org.jobsite.buildingblocks.sharedkernel.Actor;
import org.jobsite.buildingblocks.sharedkernel.PartnerId;
import org.jobsite.partnerintegration.domain.model.FieldMapping;

/** Saves the DRAFT data mapping; answers the draft's version (US-50). */
public record SaveDataMappingCommand(Actor actor, PartnerId partnerId, Set<FieldMapping> mappings)
    implements Command<Integer> {}
