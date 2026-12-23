package org.jobsite.jobseekerprofile.contracts.api;

/**
 * A skill of the seeker (package §9.3).
 *
 * @param skillCode {@code SkillCode} value
 * @param importance importance name
 * @param skillType skill type name
 * @param source where the skill came from
 * @param retired whether the taxonomy has retired the skill
 */
public record SkillDto(
    String skillCode, String importance, String skillType, String source, boolean retired) {}
