package org.jobsite.jobseekerprofile.domain.model;

import org.jobsite.buildingblocks.sharedkernel.SkillCode;

/** A confirmed skill; {@code retiredFlag} once BC-02 retires the code (INV-BC04-03). */
public record SkillEntry(
    SkillEntryId id,
    SkillCode skillCode,
    SkillImportance importance,
    SkillType skillType,
    SkillSource source,
    boolean retiredFlag) {

  SkillEntry retired() {
    return new SkillEntry(id, skillCode, importance, skillType, source, true);
  }
}
