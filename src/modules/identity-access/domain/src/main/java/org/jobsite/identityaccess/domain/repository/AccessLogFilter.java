package org.jobsite.identityaccess.domain.repository;

import java.time.Instant;
import java.util.Set;
import org.jobsite.buildingblocks.sharedkernel.UserAccountId;
import org.jobsite.identityaccess.domain.model.AccessEventType;

/**
 * Access log search criteria; {@code null} (or an empty set) matches everything.
 *
 * @param userAccountId the account
 * @param eventTypes any of these types
 * @param from inclusive lower bound
 * @param to exclusive upper bound
 * @param sourceIp the IP literal
 */
public record AccessLogFilter(
    UserAccountId userAccountId,
    Set<AccessEventType> eventTypes,
    Instant from,
    Instant to,
    String sourceIp) {

  public AccessLogFilter {
    eventTypes = eventTypes == null ? Set.of() : Set.copyOf(eventTypes);
  }
}
