package org.jobsite.taxonomy.application.command;

import org.jobsite.buildingblocks.application.Command;
import org.jobsite.buildingblocks.sharedkernel.Actor;
import org.jobsite.taxonomy.contracts.events.TaxonomyItemType;
import org.jobsite.taxonomy.domain.model.ProposedChangeId;

/**
 * Propose renaming an item; reference items as {@code "<listKey>:<code>"} (BC-02 §10
 * ProposeRename).
 */
public record ProposeRenameCommand(
    TaxonomyItemType type, String code, String labelAr, String labelEn, Actor actor)
    implements Command<ProposedChangeId> {}
