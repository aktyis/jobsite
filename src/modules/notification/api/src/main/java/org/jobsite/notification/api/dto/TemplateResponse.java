package org.jobsite.notification.api.dto;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

/** One template version of the admin API. */
public record TemplateResponse(
    String key,
    String channel,
    String language,
    String subject,
    String body,
    List<String> allowedParams,
    UUID updatedBy,
    Instant updatedAt) {}
