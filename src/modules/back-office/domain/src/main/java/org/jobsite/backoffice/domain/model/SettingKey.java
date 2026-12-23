package org.jobsite.backoffice.domain.model;

import java.util.Objects;
import java.util.regex.Pattern;
import org.jobsite.buildingblocks.domain.Identifier;
import org.jobsite.buildingblocks.domain.Result;

/**
 * Key of a system setting: {@code ^[a-z][a-z0-9-]*(\.[a-z][a-z0-9-]*)+$}, at most 100 characters,
 * the first segment is a module folder (INV-BC14-05).
 */
public record SettingKey(String value) implements Identifier {

  private static final Pattern PATTERN = Pattern.compile("^[a-z][a-z0-9-]*(\\.[a-z][a-z0-9-]*)+$");
  public static final int MAX_LENGTH = 100;

  public SettingKey {
    Objects.requireNonNull(value, "value");
  }

  public static Result<SettingKey> of(String raw) {
    if (raw == null
        || raw.length() > MAX_LENGTH
        || !PATTERN.matcher(raw).matches()
        || !ModuleFolderPolicy.contains(raw.substring(0, raw.indexOf('.')))) {
      return Result.failure(BackOfficeErrors.settingKeyInvalid());
    }
    return Result.success(new SettingKey(raw));
  }

  @Override
  public String toString() {
    return value;
  }
}
