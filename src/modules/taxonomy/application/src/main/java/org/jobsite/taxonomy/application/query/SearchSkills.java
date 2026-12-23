package org.jobsite.taxonomy.application.query;

import java.util.List;
import org.jobsite.buildingblocks.application.Query;
import org.jobsite.buildingblocks.sharedkernel.Language;
import org.jobsite.taxonomy.contracts.api.SkillType;
import org.jobsite.taxonomy.contracts.api.SkillView;

/** Skill search by label or synonym (BC-02 §10); {@code type} nullable (§12 {@code ?type}). */
public record SearchSkills(
    String q, Language lang, int limit, boolean includeRetired, SkillType type)
    implements Query<List<SkillView>> {

  public SearchSkills(String q, Language lang, int limit, boolean includeRetired) {
    this(q, lang, limit, includeRetired, null);
  }
}
