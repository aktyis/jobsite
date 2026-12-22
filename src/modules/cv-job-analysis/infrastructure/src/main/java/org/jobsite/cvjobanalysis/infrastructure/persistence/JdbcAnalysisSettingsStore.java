package org.jobsite.cvjobanalysis.infrastructure.persistence;

import static org.jobsite.cvjobanalysis.infrastructure.persistence.Sql.T;

import java.time.Instant;
import java.util.Objects;
import org.jobsite.cvjobanalysis.domain.policy.ConfidencePolicy;
import org.jobsite.cvjobanalysis.domain.port.AnalysisSettingsStore;
import org.springframework.jdbc.core.simple.JdbcClient;

/** The module's own settings table; the last change by event time wins. */
public final class JdbcAnalysisSettingsStore implements AnalysisSettingsStore {

  public static final String THRESHOLD_KEY = "cv-job-analysis.low-confidence-threshold";

  private static final System.Logger LOG =
      System.getLogger(JdbcAnalysisSettingsStore.class.getName());

  private final JdbcClient jdbc;
  private final int defaultThreshold;

  public JdbcAnalysisSettingsStore(JdbcClient jdbc, int defaultThreshold) {
    this.jdbc = Objects.requireNonNull(jdbc, "jdbc");
    this.defaultThreshold = defaultThreshold;
  }

  @Override
  public ConfidencePolicy currentConfidencePolicy() {
    String stored =
        jdbc.sql("SELECT setting_value FROM " + T + "analysis_setting WHERE setting_key = :k")
            .param("k", THRESHOLD_KEY)
            .query(String.class)
            .optional()
            .orElse(null);
    if (stored != null) {
      try {
        var policy = ConfidencePolicy.of(Integer.parseInt(stored.strip()));
        if (policy.isSuccess()) {
          return policy.value();
        }
      } catch (NumberFormatException e) {
        // fall through to the default
      }
      LOG.log(
          System.Logger.Level.WARNING,
          "stored value of " + THRESHOLD_KEY + " is invalid, default used");
    }
    return ConfidencePolicy.of(defaultThreshold).isSuccess()
        ? ConfidencePolicy.of(defaultThreshold).value()
        : ConfidencePolicy.defaultPolicy();
  }

  @Override
  public void saveConfidenceThreshold(int value, Instant changedAt) {
    jdbc.sql(
            "INSERT INTO "
                + T
                + "analysis_setting (setting_key, setting_value, changed_at) VALUES (:k, :v, :at)"
                + " ON CONFLICT (setting_key) DO UPDATE SET setting_value = EXCLUDED.setting_value,"
                + " changed_at = EXCLUDED.changed_at WHERE "
                + T
                + "analysis_setting.changed_at <= EXCLUDED.changed_at")
        .param("k", THRESHOLD_KEY)
        .param("v", Integer.toString(value))
        .param("at", Sql.ts(changedAt))
        .update();
  }
}
