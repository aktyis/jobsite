package org.jobsite.matching.domain.policy;

import org.jobsite.matching.domain.model.SeekerMatchingView;

/** Only active, employer-visible seekers are possible candidates (INV-BC11-07, FR-94). */
public final class CandidateVisibilityPolicy {

  private CandidateVisibilityPolicy() {}

  public static boolean isPossibleCandidate(SeekerMatchingView view) {
    return view.active() && view.visibleToEmployers();
  }
}
