package org.jobsite.partnerintegration.api.dto;

/** One mapping of a draft: a partner column to a standard field, with an optional transform. */
public record FieldMappingRequest(
    String partnerField, String standardField, TransformRequest transform) {}
