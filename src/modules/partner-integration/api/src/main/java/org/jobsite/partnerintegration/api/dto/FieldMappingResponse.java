package org.jobsite.partnerintegration.api.dto;

/** One mapping of a version as stored. */
public record FieldMappingResponse(
    String partnerField, String standardField, TransformRequest transform) {}
