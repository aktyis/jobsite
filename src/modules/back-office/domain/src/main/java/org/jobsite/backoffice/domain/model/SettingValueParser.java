package org.jobsite.backoffice.domain.model;

import java.math.BigDecimal;
import java.math.BigInteger;
import java.time.Duration;
import java.time.format.DateTimeParseException;
import org.jobsite.buildingblocks.domain.Result;

/** Canonical form of a setting value per type (package 7). */
public final class SettingValueParser {

  private SettingValueParser() {}

  /**
   * The canonical text of {@code raw} for the type: INTEGER and DECIMAL as plain numbers, BOOLEAN
   * as {@code true} / {@code false} (case-insensitive input), DURATION as ISO-8601, STRING as
   * given.
   */
  public static Result<String> canonicalize(SettingValueType type, String raw) {
    if (raw == null) {
      return invalid();
    }
    String text = raw.strip();
    try {
      return switch (type) {
        case INTEGER -> Result.success(new BigInteger(text).toString());
        case DECIMAL -> Result.success(new BigDecimal(text).stripTrailingZeros().toPlainString());
        case BOOLEAN -> bool(text);
        case DURATION -> Result.success(Duration.parse(text).toString());
        case STRING -> text.isEmpty() ? invalid() : Result.success(raw);
      };
    } catch (NumberFormatException | DateTimeParseException e) {
      return invalid();
    }
  }

  private static Result<String> bool(String text) {
    if (text.equalsIgnoreCase("true")) {
      return Result.success("true");
    }
    if (text.equalsIgnoreCase("false")) {
      return Result.success("false");
    }
    return invalid();
  }

  private static Result<String> invalid() {
    return Result.failure(BackOfficeErrors.settingValueInvalid());
  }
}
