package org.jobsite.employer.infrastructure.adapter;

import org.jobsite.employer.domain.model.CheckOutcome;
import org.jobsite.employer.domain.model.CompanyId;
import org.jobsite.employer.domain.model.MobileNumber;
import org.jobsite.employer.domain.model.RegistrationNumber;
import org.jobsite.employer.domain.model.VatNumber;
import org.jobsite.employer.domain.port.GovernmentRegistry;

/**
 * Phase 1 registry (TD D9, {@code jobsite.adapters.government-registry=stub}): no registry is
 * connected, every check is {@code UNAVAILABLE}, so every request goes to manual review.
 */
public final class StubGovernmentRegistry implements GovernmentRegistry {

  public StubGovernmentRegistry() {}

  @Override
  public CheckOutcome checkRegistrationNumber(RegistrationNumber n) {
    return CheckOutcome.UNAVAILABLE;
  }

  @Override
  public CheckOutcome checkVatNumber(VatNumber n) {
    return CheckOutcome.UNAVAILABLE;
  }

  @Override
  public CheckOutcome checkMobile(CompanyId companyId, MobileNumber m) {
    return CheckOutcome.UNAVAILABLE;
  }
}
