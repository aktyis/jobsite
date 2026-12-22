package org.jobsite.partnerintegration.api.dto;

import java.time.Instant;
import java.util.List;

/** A data mapping version; {@code unmappedRequiredFields} is a warning on a draft (AC-BC08-05). */
public record DataMappingVersionResponse(
    int version,
    String state,
    List<FieldMappingResponse> mappings,
    List<String> unmappedRequiredFields,
    Instant savedAt,
    Instant activatedAt,
    Instant retiredAt) {}
