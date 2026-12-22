package org.jobsite.partnerintegration.api.dto;

import java.util.List;

/** PUT /partners/{id}/data-mappings/draft body. */
public record DataMappingsRequest(List<FieldMappingRequest> mappings) {}
