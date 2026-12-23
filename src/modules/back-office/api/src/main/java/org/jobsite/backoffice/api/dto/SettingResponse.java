package org.jobsite.backoffice.api.dto;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.Set;

/** A system setting. */
public record SettingResponse(
    String settingKey,
    String valueType,
    String value,
    BigDecimal min,
    BigDecimal max,
    Set<String> allowedValues,
    String descriptionAr,
    String descriptionEn,
    Instant updatedAt) {}
