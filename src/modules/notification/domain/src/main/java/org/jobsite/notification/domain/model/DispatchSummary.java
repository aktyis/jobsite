package org.jobsite.notification.domain.model;

/** What one dispatch created. */
public record DispatchSummary(int inApp, int deliveries, int digestItems, int skippedRecipients) {

  public static final DispatchSummary NONE = new DispatchSummary(0, 0, 0, 0);

  /** The sum of two summaries. */
  public DispatchSummary plus(DispatchSummary o) {
    return new DispatchSummary(
        inApp + o.inApp,
        deliveries + o.deliveries,
        digestItems + o.digestItems,
        skippedRecipients + o.skippedRecipients);
  }
}
