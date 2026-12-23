package org.jobsite.taxonomy.api.dto;

import java.util.List;

/** A skill (BC-02 §12). */
public record SkillResponse(
    String code,
    String labelAr,
    String labelEn,
    String skillType,
    String status,
    String replacedBy,
    List<TermResponse> synonyms,
    long lastChangedInVersion) {}
