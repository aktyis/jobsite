package org.jobsite.backoffice.application.query;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.Set;

/** A setting with its constraints. */
public record SettingView(
    String settingKey,
    String valueType,
    String value,
    BigDecimal min,
    BigDecimal max,
    Set<String> allowedValues,
    String descriptionAr,
    String descriptionEn,
    Instant updatedAt) {}
