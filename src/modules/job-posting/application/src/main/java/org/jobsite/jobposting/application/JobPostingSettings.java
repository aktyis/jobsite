package org.jobsite.jobposting.application;

import java.time.ZoneId;
import java.util.Objects;

/** Tunables of the module (plan rule 11): platform zone and batch sizes of the three workers. */
public record JobPostingSettings(
    ZoneId zone, int expiryBatch, int pauseBatch, int retiredCodeFlagBatch) {

  public JobPostingSettings {
    Objects.requireNonNull(zone, "zone");
    if (expiryBatch < 1 || pauseBatch < 1 || retiredCodeFlagBatch < 1) {
      throw new IllegalArgumentException("batch sizes must be at least 1");
    }
  }

  public static JobPostingSettings defaults() {
    return new JobPostingSettings(ZoneId.of("Asia/Hebron"), 100, 50, 50);
  }
}
