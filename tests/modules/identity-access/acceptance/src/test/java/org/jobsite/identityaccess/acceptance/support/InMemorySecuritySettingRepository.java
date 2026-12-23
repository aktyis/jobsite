package org.jobsite.identityaccess.acceptance.support;

import java.time.Instant;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.UUID;
import org.jobsite.identityaccess.domain.repository.SecuritySettingRepository;

/**
 * Fake {@link SecuritySettingRepository}, seeded with the 17 defaults of package §11 exactly as
 * {@code V3__seed_security_settings.sql} seeds the table.
 */
public final class InMemorySecuritySettingRepository implements SecuritySettingRepository {

  /** Package §11 key table: key → default value. */
  public static final Map<String, String> DEFAULTS = defaults();

  private final Map<String, String> values = new LinkedHashMap<>(DEFAULTS);
  private final Map<String, UUID> sourceEvents = new LinkedHashMap<>();

  private static Map<String, String> defaults() {
    Map<String, String> m = new LinkedHashMap<>();
    m.put("identity-access.password-min-length", "8");
    m.put("identity-access.password-require-upper", "true");
    m.put("identity-access.password-require-lower", "true");
    m.put("identity-access.password-require-digit", "true");
    m.put("identity-access.password-require-symbol", "false");
    m.put("identity-access.lockout-max-failed-attempts", "5");
    m.put("identity-access.lockout-duration-minutes", "15");
    m.put("identity-access.otp-expiry-minutes", "5");
    m.put("identity-access.otp-max-attempts", "5");
    m.put("identity-access.otp-resend-min-interval-seconds", "60");
    m.put("identity-access.otp-max-resends-per-hour", "5");
    m.put("identity-access.reset-code-expiry-minutes", "10");
    m.put("identity-access.email-link-expiry-hours", "24");
    m.put("identity-access.session-timeout-minutes", "30");
    m.put("identity-access.session-warning-seconds", "120");
    m.put("identity-access.deletion-contact-grace-minutes", "60");
    m.put("identity-access.access-log-retention-days", "365");
    return Map.copyOf(m);
  }

  @Override
  public synchronized Map<String, String> findAll() {
    return Map.copyOf(values);
  }

  @Override
  public synchronized void upsert(String key, String value, Instant updatedAt, UUID sourceEventId) {
    values.put(key, value);
    if (sourceEventId != null) {
      sourceEvents.put(key, sourceEventId);
    }
  }

  /** Current stored value (test inspection). */
  public synchronized String value(String key) {
    return values.get(key);
  }
}
