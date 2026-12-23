package org.jobsite.taxonomy.domain.model;

import java.net.URI;
import java.util.Collection;
import java.util.Objects;
import java.util.Set;
import org.jobsite.buildingblocks.domain.Result;
import org.jobsite.buildingblocks.sharedkernel.Language;
import org.jobsite.buildingblocks.sharedkernel.LocalizedText;
import org.jobsite.buildingblocks.sharedkernel.SkillCode;
import org.jobsite.buildingblocks.sharedkernel.TaxonomyVersion;

/**
 * A standardized skill (BC-02 §5.1). Its synonyms count for INV-BC02-03 only while it is ACTIVE.
 */
public final class Skill extends CatalogItem<SkillCode> {

  private Set<LocalizedTerm> synonyms;
  private final SkillType skillType;
  private final URI externalRef;

  private Skill(
      SkillCode code,
      long version,
      LocalizedText label,
      Collection<LocalizedTerm> synonyms,
      SkillType skillType,
      TaxonomyItemStatus status,
      SkillCode replacedBy,
      URI externalRef,
      TaxonomyVersion introducedInVersion,
      TaxonomyVersion lastChangedInVersion,
      TaxonomyVersion retiredInVersion) {
    super(
        code,
        version,
        label,
        status,
        replacedBy,
        introducedInVersion,
        lastChangedInVersion,
        retiredInVersion);
    this.synonyms = LocalizedTerm.distinct(synonyms);
    this.skillType = Objects.requireNonNull(skillType, "skillType");
    this.externalRef = externalRef;
  }

  /** A new ACTIVE skill introduced by the release {@code version}. */
  public static Skill add(
      SkillCode code,
      LocalizedText label,
      SkillType skillType,
      Collection<LocalizedTerm> synonyms,
      URI externalRef,
      TaxonomyVersion version) {
    return new Skill(
        code,
        0,
        label,
        synonyms,
        skillType,
        TaxonomyItemStatus.ACTIVE,
        null,
        externalRef,
        version,
        version,
        null);
  }

  /** Rehydration from persistence. */
  public static Skill rehydrate(
      SkillCode code,
      LocalizedText label,
      Collection<LocalizedTerm> synonyms,
      SkillType skillType,
      TaxonomyItemStatus status,
      SkillCode replacedBy,
      URI externalRef,
      TaxonomyVersion introducedInVersion,
      TaxonomyVersion lastChangedInVersion,
      TaxonomyVersion retiredInVersion,
      long version) {
    return new Skill(
        code,
        version,
        label,
        synonyms,
        skillType,
        status,
        replacedBy,
        externalRef,
        introducedInVersion,
        lastChangedInVersion,
        retiredInVersion);
  }

  /** A copy with the same state and version (working copy for a release). */
  public Skill copy() {
    return rehydrate(
        code(),
        label(),
        synonyms,
        skillType,
        status(),
        replacedBy(),
        externalRef,
        introducedInVersion(),
        lastChangedInVersion(),
        retiredInVersion(),
        version());
  }

  /** Replaces the synonyms (SYNONYM_CHANGED). A RETIRED skill refuses (INV-BC02-04). */
  public Result<Void> changeSynonyms(
      Collection<LocalizedTerm> newSynonyms, TaxonomyVersion version) {
    Result<Void> changeable = canChange();
    if (changeable.isFailure()) {
      return changeable;
    }
    this.synonyms = LocalizedTerm.distinct(newSynonyms);
    touch(version);
    return Result.success();
  }

  /** Whether one of the synonyms has this language and normalized form. */
  public boolean hasSynonym(Language language, String normalizedTerm) {
    return synonyms.stream().anyMatch(t -> t.matches(language, normalizedTerm));
  }

  public Set<LocalizedTerm> synonyms() {
    return synonyms;
  }

  public SkillType skillType() {
    return skillType;
  }

  /** ESCO URI, or {@code null}. */
  public URI externalRef() {
    return externalRef;
  }
}
