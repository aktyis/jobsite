package org.jobsite.backoffice.integration.support;

import java.util.LinkedHashMap;
import java.util.Map;

/**
 * The 18 seeded system settings of package 5.2 (T-BC14-I01), one source for the schema test and for
 * the per-test reset: key to {type, min, max, default}. The package text says "5 BOOLEAN" but its
 * table lists four (password-require-upper / -lower / -digit / -symbol); the table is followed
 * (ambiguity recorded in the trace).
 */
public final class SeedSettings {

  public record Seed(String type, String min, String max, String value) {}

  public static final Map<String, Seed> ALL = new LinkedHashMap<>();

  static {
    put("identity-access.password-min-length", "INTEGER", "8", "64", "8");
    put("identity-access.password-require-upper", "BOOLEAN", null, null, "true");
    put("identity-access.password-require-lower", "BOOLEAN", null, null, "true");
    put("identity-access.password-require-digit", "BOOLEAN", null, null, "true");
    put("identity-access.password-require-symbol", "BOOLEAN", null, null, "false");
    put("identity-access.lockout-max-failed-attempts", "INTEGER", "3", "20", "5");
    put("identity-access.lockout-duration-minutes", "INTEGER", "1", "1440", "15");
    put("identity-access.otp-expiry-minutes", "INTEGER", "1", "30", "5");
    put("identity-access.otp-max-attempts", "INTEGER", "1", "10", "5");
    put("identity-access.otp-resend-min-interval-seconds", "INTEGER", "30", "600", "60");
    put("identity-access.otp-max-resends-per-hour", "INTEGER", "1", "20", "5");
    put("identity-access.reset-code-expiry-minutes", "INTEGER", "5", "60", "10");
    put("identity-access.email-link-expiry-hours", "INTEGER", "1", "168", "24");
    put("identity-access.session-timeout-minutes", "INTEGER", "5", "240", "30");
    put("identity-access.session-warning-seconds", "INTEGER", "30", "600", "120");
    put("identity-access.deletion-contact-grace-minutes", "INTEGER", "0", "1440", "60");
    put("identity-access.access-log-retention-days", "INTEGER", "30", "3650", "365");
    put("cv-job-analysis.low-confidence-threshold", "INTEGER", "0", "100", "70");
  }

  private static void put(String key, String type, String min, String max, String value) {
    ALL.put(key, new Seed(type, min, max, value));
  }

  private SeedSettings() {}
}
