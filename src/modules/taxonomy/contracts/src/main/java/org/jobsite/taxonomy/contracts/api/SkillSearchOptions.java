package org.jobsite.taxonomy.contracts.api;

/**
 * Options of {@link TaxonomyReader#searchSkills}.
 *
 * @param limit maximum number of results
 * @param includeRetired include RETIRED skills
 * @param skillType only this type; {@code null} for both
 */
public record SkillSearchOptions(int limit, boolean includeRetired, SkillType skillType) {}
