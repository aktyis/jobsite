package org.jobsite.employer.api.dto;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

/** {@code GET /employers/me}. */
public record MyEmployerResponse(
    UUID employerId,
    String companyName,
    String status,
    String verificationStatus,
    boolean verifiedBadge,
    String registrationStep,
    List<Member> members,
    List<CompanyDocumentResponse> documents) {

  /** One member. */
  public record Member(UUID userAccountId, String role, Instant addedAt) {}
}
