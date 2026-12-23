package org.jobsite.taxonomy.api.dto;

import java.util.Map;

/** POST /taxonomy-change-sets/current/reference-lists/{listKey}/items. */
public record AddReferenceItemRequest(
    String code, String labelAr, String labelEn, int order, Map<String, String> attributes) {}
