package org.jobsite.backoffice.contracts.api;

import java.time.Instant;

/**
 * A system setting as seen by other modules (package §9.3).
 *
 * @param settingKey the key, e.g. {@code identity-access.session-timeout-minutes}
 * @param valueType {@code INTEGER}, {@code DECIMAL}, {@code BOOLEAN}, {@code STRING} or {@code
 *     DURATION}
 * @param value the value in canonical form
 * @param updatedAt the time of the last change (or of the seed)
 */
public record SystemSettingView(
    String settingKey, String valueType, String value, Instant updatedAt) {}
