package org.jobsite.employer.application.query;

import java.util.List;
import org.jobsite.buildingblocks.sharedkernel.EmployerId;
import org.jobsite.employer.contracts.api.CompanyDocumentView;

/** {@code GET /employers/me}; documents for an OWNER only (INV-04). */
public record MyEmployerDto(
    EmployerId employerId,
    String companyName,
    String status,
    String verificationStatus,
    boolean verifiedBadge,
    String registrationStep,
    List<MemberDto> members,
    List<CompanyDocumentView> documents) {}
