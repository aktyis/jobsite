package org.jobsite.identityaccess.application.command.support;

import org.jobsite.buildingblocks.domain.Error;
import org.jobsite.buildingblocks.domain.ErrorKind;
import org.jobsite.identityaccess.contracts.api.AccessLogEntryView;
import org.jobsite.identityaccess.domain.model.AccessLogEntry;
import org.jobsite.identityaccess.domain.model.AccountType;
import org.jobsite.identityaccess.domain.model.IdentityAccessErrors;

/** Translations between the domain and the module's published contracts. */
public final class Mappings {

  private Mappings() {}

  public static AccountType toDomain(org.jobsite.identityaccess.contracts.events.AccountType type) {
    return type == null ? null : AccountType.valueOf(type.name());
  }

  public static org.jobsite.identityaccess.contracts.events.AccountType toContract(
      AccountType type) {
    return org.jobsite.identityaccess.contracts.events.AccountType.valueOf(type.name());
  }

  public static AccessLogEntryView toView(AccessLogEntry e) {
    return new AccessLogEntryView(
        e.id().value(),
        e.occurredAt(),
        e.eventType().name(),
        e.userAccountId(),
        e.actorId(),
        e.sourceIp() == null ? null : e.sourceIp().getHostAddress(),
        e.outcome().name(),
        e.detailCode());
  }

  /**
   * An IdP failure as the module's error: UNAVAILABLE stays, anything else becomes {@code other}.
   */
  public static Error idpError(Error error, Error other) {
    return error.kind() == ErrorKind.UNAVAILABLE
        ? IdentityAccessErrors.providerUnavailable()
        : other;
  }

  /** True if the IdP failure is an outage, not a refusal. */
  public static boolean isOutage(Error error) {
    return error.kind() == ErrorKind.UNAVAILABLE;
  }
}
