package org.jobsite.employer.domain.policy;

import java.time.Instant;
import org.jobsite.employer.domain.model.Employer;
import org.jobsite.employer.domain.model.EmployerStatus;
import org.jobsite.employer.domain.model.VerificationRequest;
import org.jobsite.employer.domain.model.VerificationState;
import org.jobsite.employer.domain.model.VerificationStatus;

/**
 * Aligns the employer's verification status with its latest request (package §7, Saga §3.2 step 4).
 * State based, so a repeat changes nothing: an open request → {@code PENDING}; a {@code VERIFIED}
 * or {@code REJECTED} request is applied once ({@code lastAppliedVerificationRequestId}); {@code
 * VERIFIED} is deferred while the employer is not {@code ACTIVE} (INV-03, Q-BC05-P08).
 */
public final class EmployerVerificationAlignment {

  private EmployerVerificationAlignment() {}

  /** Applies the latest request; true when the employer changed. */
  public static boolean align(Employer employer, VerificationRequest latest, Instant now) {
    if (latest.state().isOpen()) {
      if (employer.verificationStatus() == VerificationStatus.PENDING) {
        return false;
      }
      return employer.markPending().isSuccess();
    }
    if (latest.id().equals(employer.lastAppliedVerificationRequestId())
        && employer.verificationStatus() != VerificationStatus.PENDING) {
      return false;
    }
    if (latest.state() == VerificationState.REJECTED) {
      return employer.markVerificationRejected(latest.id()).isSuccess();
    }
    return employer.status() == EmployerStatus.ACTIVE
        && employer.markVerified(latest.method(), latest.id(), now).isSuccess();
  }
}
