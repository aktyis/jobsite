package org.jobsite.activitytracking.domain.policy;

import java.util.Objects;
import org.jobsite.activitytracking.domain.model.SeekerConsent;
import org.jobsite.activitytracking.domain.repository.SeekerConsentRepository;
import org.jobsite.buildingblocks.sharedkernel.JobSeekerId;

/** INV-BC10-02: signals only for a seeker with consent; no consent row means no consent. */
public final class ConsentPolicy {

  private final SeekerConsentRepository consents;

  public ConsentPolicy(SeekerConsentRepository consents) {
    this.consents = Objects.requireNonNull(consents, "consents");
  }

  public boolean allows(JobSeekerId seeker) {
    return consents.find(seeker).map(SeekerConsent::consentGiven).orElse(false);
  }
}
