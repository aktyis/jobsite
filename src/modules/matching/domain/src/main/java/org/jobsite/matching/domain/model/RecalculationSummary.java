package org.jobsite.matching.domain.model;

/** What one recalculation chunk did. */
public record RecalculationSummary(int computed, int crossed, int withdrawn, int chunks) {

  public static RecalculationSummary none() {
    return new RecalculationSummary(0, 0, 0, 0);
  }

  public RecalculationSummary plus(RecalculationSummary other) {
    return new RecalculationSummary(
        computed + other.computed,
        crossed + other.crossed,
        withdrawn + other.withdrawn,
        chunks + other.chunks);
  }
}
