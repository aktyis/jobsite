package org.jobsite.taxonomy.api.dto;

import java.util.Map;

/** POST /taxonomy-change-sets/current/reference-item-changes. */
public record ReferenceItemChangeRequest(
    String listKey, String code, Integer order, Map<String, String> attributes) {}
