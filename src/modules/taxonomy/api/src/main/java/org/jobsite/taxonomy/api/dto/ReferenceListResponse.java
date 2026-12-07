package org.jobsite.taxonomy.api.dto;

import java.util.List;

/** A reference list. */
public record ReferenceListResponse(
    String key, boolean ordered, List<ReferenceItemResponse> items) {}
