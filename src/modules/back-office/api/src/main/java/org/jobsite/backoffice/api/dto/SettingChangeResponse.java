package org.jobsite.backoffice.api.dto;

import java.time.Instant;
import java.util.UUID;

/** One change of a setting. */
public record SettingChangeResponse(
    String oldValue, String newValue, UUID changedBy, String reason, Instant at) {}
