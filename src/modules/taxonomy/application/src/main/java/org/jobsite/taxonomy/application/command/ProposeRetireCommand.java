package org.jobsite.taxonomy.application.command;

import org.jobsite.buildingblocks.application.Command;
import org.jobsite.buildingblocks.sharedkernel.Actor;
import org.jobsite.taxonomy.contracts.events.TaxonomyItemType;
import org.jobsite.taxonomy.domain.model.ProposedChangeId;

/** Propose retiring an item with an optional replacement (BC-02 §10 ProposeRetire). */
public record ProposeRetireCommand(
    TaxonomyItemType type, String code, String replacedBy, Actor actor)
    implements Command<ProposedChangeId> {}
