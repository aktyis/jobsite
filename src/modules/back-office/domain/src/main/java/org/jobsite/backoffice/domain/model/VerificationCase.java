package org.jobsite.backoffice.domain.model;

import java.time.Instant;
import java.util.List;
import org.jobsite.buildingblocks.sharedkernel.EmployerId;

/** The open verification case of an employer as BC-05 shows it to an officer. */
public record VerificationCase(
    EmployerId employerId,
    String status,
    String companyName,
    String companyId,
    String registrationNumber,
    String vatNumber,
    String email,
    String mobile,
    List<VerificationDocument> documents,
    Instant openedAt) {

  public VerificationCase {
    documents = List.copyOf(documents);
  }
}
