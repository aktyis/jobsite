package org.jobsite.employer.contracts.api;

import java.net.URI;
import java.util.Optional;
import org.jobsite.buildingblocks.contracts.StaffOnly;
import org.jobsite.buildingblocks.domain.Result;
import org.jobsite.buildingblocks.sharedkernel.DocumentId;
import org.jobsite.buildingblocks.sharedkernel.EmployerId;
import org.jobsite.buildingblocks.sharedkernel.UserAccountId;

/** Verification queue details for BC-14, incl. documents (US-31 AC1, US-34 AC3; package §9.3). */
@StaffOnly
public interface EmployerVerificationReader {

  /** The open verification case of the employer, or empty if none is open. */
  Optional<VerificationCaseView> findOpenCase(EmployerId employerId);

  /**
   * Signed URL (TTL 5 min) for one company document of this employer. BC-14 has checked the officer
   * role; the officer ID is only logged (XR-16). Failures: {@code EMPLOYER_DOCUMENT_NOT_FOUND},
   * {@code EMPLOYER_DOCUMENT_STORE_UNAVAILABLE}.
   */
  Result<URI> documentUrl(EmployerId employerId, DocumentId documentId, UserAccountId officerId);
}
