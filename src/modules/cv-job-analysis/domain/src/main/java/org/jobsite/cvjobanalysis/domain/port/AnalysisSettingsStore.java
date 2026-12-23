package org.jobsite.cvjobanalysis.domain.port;

import java.time.Instant;
import org.jobsite.cvjobanalysis.domain.policy.ConfidencePolicy;

/** The module's own settings; a save with an older change time than the stored one is ignored. */
public interface AnalysisSettingsStore {
  ConfidencePolicy currentConfidencePolicy();

  void saveConfidenceThreshold(int value, Instant changedAt);
}
