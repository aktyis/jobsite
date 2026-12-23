package org.jobsite.taxonomy.application.command;

import java.net.URI;
import java.util.List;
import org.jobsite.buildingblocks.application.Command;
import org.jobsite.buildingblocks.sharedkernel.Actor;
import org.jobsite.taxonomy.contracts.api.SkillType;
import org.jobsite.taxonomy.contracts.api.TermView;
import org.jobsite.taxonomy.domain.model.ProposedChangeId;

/** Propose adding a skill (BC-02 §10 ProposeAddSkill). */
public record ProposeAddSkillCommand(
    String code,
    String labelAr,
    String labelEn,
    SkillType type,
    List<TermView> synonyms,
    URI externalRef,
    Actor actor)
    implements Command<ProposedChangeId> {}
