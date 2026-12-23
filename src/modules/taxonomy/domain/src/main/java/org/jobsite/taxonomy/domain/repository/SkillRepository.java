package org.jobsite.taxonomy.domain.repository;

import java.util.Collection;
import java.util.List;
import java.util.Optional;
import org.jobsite.buildingblocks.sharedkernel.Language;
import org.jobsite.buildingblocks.sharedkernel.SkillCode;
import org.jobsite.taxonomy.domain.model.Skill;
import org.jobsite.taxonomy.domain.model.SkillType;

/** Published skills (BC-02 §11 {@code skill}, {@code skill_synonym}). */
public interface SkillRepository {

  Optional<Skill> findByCode(SkillCode code);

  /** The known skills among the codes, any status. */
  List<Skill> findByCodes(Collection<SkillCode> codes);

  /** ACTIVE skills whose normalized label or synonym in {@code language} equals the term. */
  List<Skill> findActiveByNormalizedTerm(Language language, String normalizedTerm);

  /** Label or synonym contains the normalized query; ACTIVE only unless {@code includeRetired}. */
  List<Skill> search(
      String normalizedQuery,
      Language language,
      int limit,
      boolean includeRetired,
      SkillType skillType);

  List<Skill> findAll();

  void save(Skill skill);
}
