package org.jobsite.identityaccess.domain.policy;

import java.util.Locale;
import java.util.Optional;
import org.jobsite.buildingblocks.domain.Result;
import org.jobsite.identityaccess.domain.model.IdentityAccessErrors;

/** The 17 {@code identity-access.*} security settings of package §11 with type, range, default. */
public enum SecuritySettingKey {
  PASSWORD_MIN_LENGTH("identity-access.password-min-length", 8, 64, "8"),
  PASSWORD_REQUIRE_UPPER("identity-access.password-require-upper", "true"),
  PASSWORD_REQUIRE_LOWER("identity-access.password-require-lower", "true"),
  PASSWORD_REQUIRE_DIGIT("identity-access.password-require-digit", "true"),
  PASSWORD_REQUIRE_SYMBOL("identity-access.password-require-symbol", "false"),
  LOCKOUT_MAX_FAILED_ATTEMPTS("identity-access.lockout-max-failed-attempts", 3, 20, "5"),
  LOCKOUT_DURATION_MINUTES("identity-access.lockout-duration-minutes", 1, 1440, "15"),
  OTP_EXPIRY_MINUTES("identity-access.otp-expiry-minutes", 1, 30, "5"),
  OTP_MAX_ATTEMPTS("identity-access.otp-max-attempts", 1, 10, "5"),
  OTP_RESEND_MIN_INTERVAL_SECONDS("identity-access.otp-resend-min-interval-seconds", 30, 600, "60"),
  OTP_MAX_RESENDS_PER_HOUR("identity-access.otp-max-resends-per-hour", 1, 20, "5"),
  RESET_CODE_EXPIRY_MINUTES("identity-access.reset-code-expiry-minutes", 5, 60, "10"),
  EMAIL_LINK_EXPIRY_HOURS("identity-access.email-link-expiry-hours", 1, 168, "24"),
  SESSION_TIMEOUT_MINUTES("identity-access.session-timeout-minutes", 5, 240, "30"),
  SESSION_WARNING_SECONDS("identity-access.session-warning-seconds", 30, 600, "120"),
  DELETION_CONTACT_GRACE_MINUTES("identity-access.deletion-contact-grace-minutes", 0, 1440, "60"),
  ACCESS_LOG_RETENTION_DAYS("identity-access.access-log-retention-days", 30, 3650, "365");

  /** Prefix of every key this module consumes from #39. */
  public static final String PREFIX = "identity-access.";

  private final String key;
  private final boolean bool;
  private final int min;
  private final int max;
  private final String defaultValue;

  SecuritySettingKey(String key, int min, int max, String defaultValue) {
    this.key = key;
    this.bool = false;
    this.min = min;
    this.max = max;
    this.defaultValue = defaultValue;
  }

  SecuritySettingKey(String key, String defaultValue) {
    this.key = key;
    this.bool = true;
    this.min = 0;
    this.max = 0;
    this.defaultValue = defaultValue;
  }

  public String key() {
    return key;
  }

  public String defaultValue() {
    return defaultValue;
  }

  /** The key with this name, if it is one of the 17. */
  public static Optional<SecuritySettingKey> byKey(String key) {
    for (SecuritySettingKey k : values()) {
      if (k.key.equals(key)) {
        return Optional.of(k);
      }
    }
    return Optional.empty();
  }

  /**
   * The canonical value if {@code raw} has the right type and range, else {@code
   * IDENTITY_ACCESS_SETTING_INVALID}.
   */
  public Result<String> validate(String raw) {
    if (raw == null) {
      return Result.failure(IdentityAccessErrors.settingInvalid());
    }
    String text = raw.trim();
    if (bool) {
      String lower = text.toLowerCase(Locale.ROOT);
      return lower.equals("true") || lower.equals("false")
          ? Result.success(lower)
          : Result.failure(IdentityAccessErrors.settingInvalid());
    }
    int value;
    try {
      value = Integer.parseInt(text);
    } catch (NumberFormatException e) {
      return Result.failure(IdentityAccessErrors.settingInvalid());
    }
    return value < min || value > max
        ? Result.failure(IdentityAccessErrors.settingInvalid())
        : Result.success(Integer.toString(value));
  }
}
