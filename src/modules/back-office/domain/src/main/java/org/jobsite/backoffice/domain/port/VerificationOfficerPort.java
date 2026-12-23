package org.jobsite.backoffice.domain.port;

import java.net.URI;
import java.util.Optional;
import org.jobsite.backoffice.domain.model.VerificationCase;
import org.jobsite.buildingblocks.domain.Result;
import org.jobsite.buildingblocks.sharedkernel.DocumentId;
import org.jobsite.buildingblocks.sharedkernel.EmployerId;
import org.jobsite.buildingblocks.sharedkernel.UserAccountId;

/** BC-05 verification decisions and reads. */
public interface VerificationOfficerPort {

  Result<Void> approve(EmployerId id, UserAccountId officer);

  Result<Void> reject(EmployerId id, UserAccountId officer, String reason);

  Result<Void> markContacted(EmployerId id, UserAccountId officer, String note);

  Result<Void> returnToManualReview(EmployerId id, UserAccountId officer);

  Result<Optional<VerificationCase>> findOpenCase(EmployerId id);

  Result<URI> documentUrl(EmployerId id, DocumentId documentId, UserAccountId officer);
}
