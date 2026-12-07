package org.jobsite.taxonomy.infrastructure.persistence;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

/** Row of {@code taxonomy.skill}; synonyms live in {@code skill_synonym} (written by SQL). */
@Entity(name = "TaxonomySkill")
@Table(schema = "taxonomy", name = "skill")
public class SkillJpaEntity extends CatalogColumns {

  @Id
  @Column(name = "skill_code", length = 64)
  String code;

  @Column(name = "skill_type", nullable = false, length = 8)
  String skillType;

  @Column(name = "external_ref", length = 512)
  String externalRef;

  protected SkillJpaEntity() {}
}
