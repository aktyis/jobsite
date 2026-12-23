package org.jobsite.employer.contracts.api;

import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.jobsite.buildingblocks.sharedkernel.EmployerId;

/**
 * An open verification case as shown to the officer (package §9.3).
 *
 * @param verificationRequestId the verification request
 * @param employerId the employer
 * @param state request state name
 * @param companyName company name
 * @param companyId company ID
 * @param registrationNumber registration number
 * @param vatNumber VAT number
 * @param email contact email
 * @param mobile contact mobile (E.164)
 * @param autoCheckResult automatic check outcome per check
 * @param documents uploaded company documents
 * @param decisions officer decisions so far
 * @param openedAt time the request was opened
 */
public record VerificationCaseView(
    UUID verificationRequestId,
    EmployerId employerId,
    String state,
    String companyName,
    String companyId,
    String registrationNumber,
    String vatNumber,
    String email,
    String mobile,
    Map<String, String> autoCheckResult,
    List<CompanyDocumentView> documents,
    List<DecisionView> decisions,
    Instant openedAt) {}
