package org.jobsite.employer.domain.port;

import org.jobsite.employer.domain.model.CheckOutcome;
import org.jobsite.employer.domain.model.CompanyId;
import org.jobsite.employer.domain.model.MobileNumber;
import org.jobsite.employer.domain.model.RegistrationNumber;
import org.jobsite.employer.domain.model.VatNumber;

/** The external government registry (ACL, package §9.2). Must be called outside a transaction. */
public interface GovernmentRegistry {

  CheckOutcome checkRegistrationNumber(RegistrationNumber n);

  CheckOutcome checkVatNumber(VatNumber n);

  CheckOutcome checkMobile(CompanyId companyId, MobileNumber m);
}
