package org.jobsite.matching.domain.policy;

import org.jobsite.matching.domain.model.SeekerMatchingView;

/** Behavior is used only while the seeker consents (default off, INV-BC11-27). */
public final class BehaviorConsentPolicy {

  private BehaviorConsentPolicy() {}

  public static boolean mayUseBehavior(SeekerMatchingView view) {
    return view.behaviorConsent();
  }
}
