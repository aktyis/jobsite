package org.jobsite.backoffice.api.dto;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

/** An open verification case. */
public record VerificationCaseResponse(
    UUID employerId,
    String status,
    String companyName,
    String companyId,
    String registrationNumber,
    String vatNumber,
    String email,
    String mobile,
    List<VerificationDocumentResponse> documents,
    Instant openedAt) {}
