package org.jobsite.notification.api.dto;

import java.util.Map;

/** POST .../preview: sample values of the placeholders. */
public record PreviewRequest(Map<String, String> params) {}
