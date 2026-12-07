package org.jobsite.taxonomy.application.command;

import java.util.List;
import org.jobsite.buildingblocks.application.Command;
import org.jobsite.buildingblocks.sharedkernel.Actor;
import org.jobsite.buildingblocks.sharedkernel.SkillCode;
import org.jobsite.taxonomy.contracts.api.TermView;
import org.jobsite.taxonomy.domain.model.ProposedChangeId;

/** Propose replacing a skill's synonyms (BC-02 §10 ProposeSynonymChange). */
public record ProposeSynonymChangeCommand(SkillCode code, List<TermView> synonyms, Actor actor)
    implements Command<ProposedChangeId> {}
