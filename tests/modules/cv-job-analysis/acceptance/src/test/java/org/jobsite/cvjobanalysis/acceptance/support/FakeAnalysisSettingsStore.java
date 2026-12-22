package org.jobsite.cvjobanalysis.acceptance.support;

import java.time.Instant;
import org.jobsite.cvjobanalysis.domain.policy.ConfidencePolicy;
import org.jobsite.cvjobanalysis.domain.port.AnalysisSettingsStore;

/**
 * Port fake of the settings row: default 70 (no row); the last writer by {@code changedAt} wins and
 * an older change is ignored, like the guarded upsert of the real store (T-BC09-I13b covers the
 * database side).
 */
public final class FakeAnalysisSettingsStore implements AnalysisSettingsStore, Snapshottable {

  private record Row(int value, Instant changedAt) {}

  private Row row;

  @Override
  public ConfidencePolicy currentConfidencePolicy() {
    return row == null
        ? ConfidencePolicy.defaultPolicy()
        : ConfidencePolicy.of(row.value()).value();
  }

  @Override
  public void saveConfidenceThreshold(int value, Instant changedAt) {
    if (row == null || !changedAt.isBefore(row.changedAt())) {
      row = new Row(value, changedAt);
    }
  }

  public int threshold() {
    return currentConfidencePolicy().lowConfidenceThreshold();
  }

  @Override
  public Object snapshot() {
    return row;
  }

  @Override
  public void restore(Object snapshot) {
    row = (Row) snapshot;
  }
}
