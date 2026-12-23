package org.jobsite.cvjobanalysis.domain.port;

import org.jobsite.buildingblocks.sharedkernel.SkillCode;
import org.jobsite.cvjobanalysis.domain.model.SkillImportance;
import org.jobsite.cvjobanalysis.domain.model.SkillType;

/** A confirmed skill of a seeker. */
public record SeekerSkill(SkillCode code, SkillImportance importance, SkillType type) {}
