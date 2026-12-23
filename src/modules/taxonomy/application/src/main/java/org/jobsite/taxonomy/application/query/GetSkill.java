package org.jobsite.taxonomy.application.query;

import org.jobsite.buildingblocks.application.Query;
import org.jobsite.taxonomy.contracts.api.SkillView;

/** A skill by code, RETIRED included (BC-02 §10 GetItem(SKILL)). */
public record GetSkill(String code) implements Query<SkillView> {}
