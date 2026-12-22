package org.jobsite.employer.application.command;

import java.time.Instant;
import org.jobsite.buildingblocks.sharedkernel.EmployerId;
import org.jobsite.employer.domain.model.CompanyIdentity;
import org.jobsite.employer.domain.model.MobileNumber;
import org.jobsite.employer.domain.model.VerificationRequestId;

/** A leased request with everything the registry check needs (no re-read before the call). */
public record ClaimedAutoCheck(
    VerificationRequestId requestId,
    EmployerId employerId,
    CompanyIdentity companyIdentity,
    MobileNumber mobile,
    Instant leaseUntil) {}
