package org.jobsite.jobposting.api.dto;

import org.jobsite.jobposting.domain.model.VisibilityType;

/** Body of PUT {@code /{id}/visibility}. */
public record VisibilityRequest(VisibilityType type, String audience) {}
