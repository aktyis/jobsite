package org.jobsite.taxonomy.contracts.api;

import java.util.List;
import org.jobsite.buildingblocks.sharedkernel.SkillCode;
import org.jobsite.buildingblocks.sharedkernel.TaxonomyVersion;

/**
 * A skill.
 *
 * @param code skill code
 * @param labelAr Arabic label
 * @param labelEn English label
 * @param skillType hard or soft
 * @param status ACTIVE or RETIRED
 * @param replacedBy replacement code; {@code null} unless RETIRED with a replacement
 * @param synonyms synonyms per language
 * @param lastChangedInVersion release of the last change
 */
public record SkillView(
    SkillCode code,
    String labelAr,
    String labelEn,
    SkillType skillType,
    TaxonomyItemStatus status,
    SkillCode replacedBy,
    List<TermView> synonyms,
    TaxonomyVersion lastChangedInVersion) {}
