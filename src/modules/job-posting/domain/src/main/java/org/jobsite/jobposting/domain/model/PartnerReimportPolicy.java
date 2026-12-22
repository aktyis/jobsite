package org.jobsite.jobposting.domain.model;

import java.time.LocalDate;

/** G-XQ-40: what a re-import of a known (partner, ref) does, by the posting's current status. */
public final class PartnerReimportPolicy {

  private PartnerReimportPolicy() {}

  public static ReimportDecision decide(
      JobPostingStatus current, LocalDate validThrough, LocalDate today) {
    return switch (current) {
      case ACTIVE -> ReimportDecision.UPDATE_WITH_EVENT;
      case EXPIRED ->
          validThrough.isAfter(today) ? ReimportDecision.RENEW : ReimportDecision.UPDATE_SILENT;
      case DRAFT, PAUSED, SUSPENDED -> ReimportDecision.UPDATE_SILENT;
      case ARCHIVED -> ReimportDecision.REJECT;
    };
  }
}
