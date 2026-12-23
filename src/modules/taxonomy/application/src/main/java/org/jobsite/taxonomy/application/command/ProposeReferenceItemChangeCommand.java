package org.jobsite.taxonomy.application.command;

import java.util.Map;
import org.jobsite.buildingblocks.application.Command;
import org.jobsite.buildingblocks.sharedkernel.Actor;
import org.jobsite.taxonomy.contracts.api.ReferenceListKey;
import org.jobsite.taxonomy.domain.model.ProposedChangeId;

/** Propose changing a reference item's order/attributes (BC-02 §10 ProposeReferenceItemChange). */
public record ProposeReferenceItemChangeCommand(
    ReferenceListKey key, String code, Integer order, Map<String, String> attributes, Actor actor)
    implements Command<ProposedChangeId> {}
