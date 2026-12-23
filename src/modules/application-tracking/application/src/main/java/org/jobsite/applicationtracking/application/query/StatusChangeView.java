package org.jobsite.applicationtracking.application.query;

import java.time.Instant;
import org.jobsite.applicationtracking.domain.model.StatusChange;

/** One history entry as clients see it; no user ids (package section 10). */
public record StatusChangeView(
    String from, String to, String actorType, Instant at, String closureReason) {

  static StatusChangeView of(StatusChange change) {
    return new StatusChangeView(
        change.from() == null ? null : change.from().name(),
        change.to().name(),
        change.actorType().name(),
        change.at(),
        change.closureReason() == null ? null : change.closureReason().name());
  }
}
