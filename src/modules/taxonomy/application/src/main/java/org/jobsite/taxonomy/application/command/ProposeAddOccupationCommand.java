package org.jobsite.taxonomy.application.command;

import java.net.URI;
import org.jobsite.buildingblocks.application.Command;
import org.jobsite.buildingblocks.sharedkernel.Actor;
import org.jobsite.taxonomy.domain.model.ProposedChangeId;

/** Propose adding an occupation (BC-02 §10 ProposeAddOccupation). */
public record ProposeAddOccupationCommand(
    String code, String labelAr, String labelEn, String parentCode, URI externalRef, Actor actor)
    implements Command<ProposedChangeId> {}
