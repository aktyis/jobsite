package org.jobsite.identityaccess.domain.policy;

import java.time.Duration;
import java.util.Map;
import java.util.Objects;

/**
 * The policies built from the {@code security_setting} rows (package §7 {@code
 * SecuritySettingsProvider}); a missing or invalid stored value falls back to its default.
 *
 * @param password password rules
 * @param lockout lockout rules
 * @param otp one-time code rules
 * @param session idle timeout rules
 * @param purge deletion grace period
 * @param accessLogRetention how long access log partitions are kept
 */
public record SecuritySettings(
    PasswordPolicy password,
    LockoutPolicy lockout,
    OtpPolicy otp,
    SessionPolicy session,
    PurgePolicy purge,
    Duration accessLogRetention) {

  public SecuritySettings {
    Objects.requireNonNull(password, "password");
    Objects.requireNonNull(lockout, "lockout");
    Objects.requireNonNull(otp, "otp");
    Objects.requireNonNull(session, "session");
    Objects.requireNonNull(purge, "purge");
    Objects.requireNonNull(accessLogRetention, "accessLogRetention");
  }

  /** The policies of the stored values (defaults for missing or invalid ones). */
  public static SecuritySettings from(Map<String, String> stored) {
    Values v = new Values(stored);
    int timeout = v.integer(SecuritySettingKey.SESSION_TIMEOUT_MINUTES);
    int warning = v.integer(SecuritySettingKey.SESSION_WARNING_SECONDS);
    if (Duration.ofSeconds(warning).compareTo(Duration.ofMinutes(timeout)) >= 0) {
      warning = Integer.parseInt(SecuritySettingKey.SESSION_WARNING_SECONDS.defaultValue());
    }
    return new SecuritySettings(
        new PasswordPolicy(
            v.integer(SecuritySettingKey.PASSWORD_MIN_LENGTH),
            v.bool(SecuritySettingKey.PASSWORD_REQUIRE_UPPER),
            v.bool(SecuritySettingKey.PASSWORD_REQUIRE_LOWER),
            v.bool(SecuritySettingKey.PASSWORD_REQUIRE_DIGIT),
            v.bool(SecuritySettingKey.PASSWORD_REQUIRE_SYMBOL)),
        new LockoutPolicy(
            v.integer(SecuritySettingKey.LOCKOUT_MAX_FAILED_ATTEMPTS),
            Duration.ofMinutes(v.integer(SecuritySettingKey.LOCKOUT_DURATION_MINUTES))),
        new OtpPolicy(
            6,
            Duration.ofMinutes(v.integer(SecuritySettingKey.OTP_EXPIRY_MINUTES)),
            v.integer(SecuritySettingKey.OTP_MAX_ATTEMPTS),
            Duration.ofSeconds(v.integer(SecuritySettingKey.OTP_RESEND_MIN_INTERVAL_SECONDS)),
            v.integer(SecuritySettingKey.OTP_MAX_RESENDS_PER_HOUR),
            Duration.ofMinutes(v.integer(SecuritySettingKey.RESET_CODE_EXPIRY_MINUTES)),
            Duration.ofHours(v.integer(SecuritySettingKey.EMAIL_LINK_EXPIRY_HOURS))),
        new SessionPolicy(Duration.ofMinutes(timeout), Duration.ofSeconds(warning)),
        new PurgePolicy(
            Duration.ofMinutes(v.integer(SecuritySettingKey.DELETION_CONTACT_GRACE_MINUTES))),
        Duration.ofDays(v.integer(SecuritySettingKey.ACCESS_LOG_RETENTION_DAYS)));
  }

  /** The policies of the §11 defaults. */
  public static SecuritySettings defaults() {
    return from(Map.of());
  }

  private record Values(Map<String, String> stored) {

    String text(SecuritySettingKey key) {
      String raw = stored.get(key.key());
      if (raw != null) {
        var valid = key.validate(raw);
        if (valid.isSuccess()) {
          return valid.value();
        }
      }
      return key.defaultValue();
    }

    int integer(SecuritySettingKey key) {
      return Integer.parseInt(text(key));
    }

    boolean bool(SecuritySettingKey key) {
      return Boolean.parseBoolean(text(key));
    }
  }
}
