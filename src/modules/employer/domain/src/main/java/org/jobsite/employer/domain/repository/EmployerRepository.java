package org.jobsite.employer.domain.repository;

import java.util.Optional;
import org.jobsite.buildingblocks.domain.Result;
import org.jobsite.buildingblocks.sharedkernel.EmployerId;
import org.jobsite.buildingblocks.sharedkernel.UserAccountId;
import org.jobsite.employer.domain.model.CompanyId;
import org.jobsite.employer.domain.model.Employer;
import org.jobsite.employer.domain.model.EmployerSearchPage;
import org.jobsite.employer.domain.model.EmployerStatus;
import org.jobsite.employer.domain.model.RegistrationNumber;

/**
 * Employers. {@code add}/{@code save} write at once, so unique guards surface in the handler as
 * failures ({@code _COMPANY_ID_TAKEN}, {@code _REGISTRATION_NUMBER_TAKEN}, {@code
 * _USER_ALREADY_MEMBER}; Q-BC05-P12).
 */
public interface EmployerRepository {

  Optional<Employer> findById(EmployerId id);

  Optional<Employer> findByMemberUserAccountId(UserAccountId userAccountId);

  boolean existsByCompanyId(CompanyId companyId);

  boolean existsByRegistrationNumber(RegistrationNumber registrationNumber);

  Result<Void> add(Employer employer);

  Result<Void> save(Employer employer);

  /** Sorted by {@code registeredAt} descending; {@code status} null = all. */
  EmployerSearchPage search(EmployerStatus status, int page, int size);
}
