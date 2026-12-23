package org.jobsite.applicationtracking.domain.policy;

import java.util.Objects;
import org.jobsite.applicationtracking.domain.model.Application;

/** INV-BC13-13 and 16: purged applications and applications of a hidden applicant are invisible. */
public final class ApplicationVisibilityPolicy {

  /** Whether an employer may see the application at all. */
  public boolean isVisibleToEmployer(Application application, boolean applicantHidden) {
    Objects.requireNonNull(application, "application");
    return !application.purged() && application.jobSeekerId() != null && !applicantHidden;
  }
}
