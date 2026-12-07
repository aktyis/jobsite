package org.jobsite.taxonomy.application.command;

import java.util.Map;
import org.jobsite.buildingblocks.application.Command;
import org.jobsite.buildingblocks.sharedkernel.Actor;
import org.jobsite.taxonomy.contracts.api.ReferenceListKey;
import org.jobsite.taxonomy.domain.model.ProposedChangeId;

/** Propose adding a reference item (BC-02 §10 ProposeAddReferenceItem). */
public record ProposeAddReferenceItemCommand(
    ReferenceListKey key,
    String code,
    String labelAr,
    String labelEn,
    int order,
    Map<String, String> attributes,
    Actor actor)
    implements Command<ProposedChangeId> {}
