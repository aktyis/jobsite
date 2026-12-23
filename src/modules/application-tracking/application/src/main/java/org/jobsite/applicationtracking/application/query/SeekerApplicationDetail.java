package org.jobsite.applicationtracking.application.query;

import java.util.List;

/** One of the seeker's applications with its status history. */
public record SeekerApplicationDetail(SeekerApplicationView view, List<StatusChangeView> history) {

  public SeekerApplicationDetail {
    history = List.copyOf(history);
  }
}
