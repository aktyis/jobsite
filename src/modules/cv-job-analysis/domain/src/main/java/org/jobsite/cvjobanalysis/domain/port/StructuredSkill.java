package org.jobsite.cvjobanalysis.domain.port;

import org.jobsite.buildingblocks.sharedkernel.SkillCode;
import org.jobsite.cvjobanalysis.domain.model.SkillImportance;

/** A skill of the structured posting form. */
public record StructuredSkill(SkillCode code, SkillImportance importance) {}
