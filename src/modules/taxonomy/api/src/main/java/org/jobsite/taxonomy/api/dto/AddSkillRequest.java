package org.jobsite.taxonomy.api.dto;

import java.net.URI;
import java.util.List;
import org.jobsite.taxonomy.contracts.api.SkillType;

/** POST /taxonomy-change-sets/current/skills (BC-02 §12). */
public record AddSkillRequest(
    String code,
    String labelAr,
    String labelEn,
    SkillType skillType,
    List<TermRequest> synonyms,
    URI externalRef) {}
