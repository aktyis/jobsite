package org.jobsite.partnerintegration.domain.policy;

/** Size limits of an uploaded partner file (BC08-Q12). */
public record ImportFileLimits(long maxBytes, int maxRows) {

  public ImportFileLimits {
    if (maxBytes < 1 || maxRows < 1) {
      throw new IllegalArgumentException("limits must be positive");
    }
  }

  public boolean tooManyBytes(long bytes) {
    return bytes > maxBytes;
  }

  public boolean tooManyRows(long rows) {
    return rows > maxRows;
  }
}
