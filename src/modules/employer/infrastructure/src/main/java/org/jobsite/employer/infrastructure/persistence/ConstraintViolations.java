package org.jobsite.employer.infrastructure.persistence;

import java.util.Map;
import java.util.Optional;
import java.util.function.Supplier;
import org.jobsite.buildingblocks.domain.Error;
import org.jobsite.employer.domain.model.EmployerErrors;
import org.springframework.dao.DataIntegrityViolationException;

/** Maps the named unique constraints of the employer schema to EMPLOYER_ errors (Q-BC05-P12). */
final class ConstraintViolations {

  private static final Map<String, Supplier<Error>> BY_NAME =
      Map.of(
          "uq_employer_company_id", EmployerErrors::companyIdTaken,
          "uq_employer_registration_number", EmployerErrors::registrationNumberTaken,
          "pk_employer_membership", EmployerErrors::userAlreadyMember,
          "uq_verification_open", EmployerErrors::verificationOpenExists);

  private ConstraintViolations() {}

  /** The error for a violated named constraint, or empty (the exception is then rethrown). */
  static Optional<Error> map(DataIntegrityViolationException ex) {
    String message = String.valueOf(ex.getMostSpecificCause().getMessage());
    return BY_NAME.entrySet().stream()
        .filter(e -> message.contains(e.getKey()))
        .findFirst()
        .map(e -> e.getValue().get());
  }
}
