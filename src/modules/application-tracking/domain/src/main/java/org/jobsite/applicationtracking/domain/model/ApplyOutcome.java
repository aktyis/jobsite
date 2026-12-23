package org.jobsite.applicationtracking.domain.model;

import java.net.URI;
import java.util.Objects;

/** Result of ApplyToJob. */
public sealed interface ApplyOutcome
    permits ApplyOutcome.Submitted, ApplyOutcome.RedirectToPartner {

  /** The application was created. */
  record Submitted(ApplicationId applicationId) implements ApplyOutcome {
    public Submitted {
      Objects.requireNonNull(applicationId, "applicationId");
    }
  }

  /** Partner job: the seeker goes to the original advert. */
  record RedirectToPartner(URI backlinkUrl) implements ApplyOutcome {
    public RedirectToPartner {
      Objects.requireNonNull(backlinkUrl, "backlinkUrl");
    }
  }
}
