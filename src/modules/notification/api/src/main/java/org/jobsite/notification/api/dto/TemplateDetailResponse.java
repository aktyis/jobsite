package org.jobsite.notification.api.dto;

import java.util.List;

/** All channel and language versions of one template key. */
public record TemplateDetailResponse(
    String key, List<String> allowedParams, List<TemplateResponse> versions) {}
