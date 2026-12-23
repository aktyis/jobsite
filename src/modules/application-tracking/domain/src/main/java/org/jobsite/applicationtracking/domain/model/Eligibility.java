package org.jobsite.applicationtracking.domain.model;

import java.net.URI;
import java.util.Objects;

/** Whether a job takes applications on the platform (INV-BC13-02, 03). */
public sealed interface Eligibility
    permits Eligibility.Eligible, Eligibility.RedirectToPartner, Eligibility.NotOpen {

  /** An ACTIVE employer job. */
  record Eligible() implements Eligibility {}

  /** An ACTIVE partner job: the seeker is sent to the backlink. */
  record RedirectToPartner(URI backlinkUrl) implements Eligibility {
    public RedirectToPartner {
      Objects.requireNonNull(backlinkUrl, "backlinkUrl");
    }
  }

  /** Not ACTIVE, or not an application target. */
  record NotOpen() implements Eligibility {}
}
