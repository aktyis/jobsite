package org.jobsite.cvjobanalysis.contracts.api;

/**
 * A skill with its importance in a matching profile.
 *
 * @param skillCode {@code SkillCode} value
 * @param importance PRIMARY, SECONDARY (seeker) or REQUIRED, PREFERRED (job)
 * @param skillType HARD or SOFT
 */
public record WeightedSkillView(String skillCode, String importance, String skillType) {}
