package org.jobsite.partnerintegration.infrastructure.persistence;

import java.util.Map;
import java.util.Optional;
import java.util.function.Supplier;
import org.jobsite.buildingblocks.domain.Error;
import org.jobsite.partnerintegration.domain.model.PartnerIntegrationErrors;
import org.springframework.dao.DataIntegrityViolationException;

/**
 * Maps the named unique indexes of the partner_integration schema to PARTNER_INTEGRATION_ errors.
 */
final class ConstraintViolations {

  private static final Map<String, Supplier<Error>> BY_NAME =
      Map.of(
          "uq_partner_website", PartnerIntegrationErrors::duplicateWebsite,
          "uq_partner_contact_user", PartnerIntegrationErrors::userAlreadyPartner);

  private ConstraintViolations() {}

  /** The error for a violated named index, or empty (the exception is then rethrown). */
  static Optional<Error> map(DataIntegrityViolationException ex) {
    String message = String.valueOf(ex.getMostSpecificCause().getMessage());
    return BY_NAME.entrySet().stream()
        .filter(e -> message.contains(e.getKey()))
        .findFirst()
        .map(e -> e.getValue().get());
  }
}
