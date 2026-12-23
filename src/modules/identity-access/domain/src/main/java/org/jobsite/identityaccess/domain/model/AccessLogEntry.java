package org.jobsite.identityaccess.domain.model;

import java.net.InetAddress;
import java.time.Instant;
import java.util.Objects;
import org.jobsite.buildingblocks.sharedkernel.UserAccountId;

/**
 * Immutable access log row (package §5.2, INV-BC01-13/14): ids, enums, time, IP, user agent and an
 * error code only, never a secret or free text.
 *
 * @param id entry id
 * @param occurredAt when
 * @param eventType what
 * @param userAccountId the account concerned, if known
 * @param actorId the admin or owner who acted, {@code null} for the user or SYSTEM
 * @param sourceIp the caller's IP, if any
 * @param userAgent the caller's user agent (at most 256 characters), if any
 * @param outcome success or failure
 * @param detailCode an error code, if any
 */
public record AccessLogEntry(
    AccessLogEntryId id,
    Instant occurredAt,
    AccessEventType eventType,
    UserAccountId userAccountId,
    UserAccountId actorId,
    InetAddress sourceIp,
    String userAgent,
    AccessOutcome outcome,
    String detailCode) {

  /** Maximum stored user agent length. */
  public static final int MAX_USER_AGENT = 256;

  public AccessLogEntry {
    Objects.requireNonNull(id, "id");
    Objects.requireNonNull(occurredAt, "occurredAt");
    Objects.requireNonNull(eventType, "eventType");
    Objects.requireNonNull(outcome, "outcome");
    if (userAgent != null && userAgent.length() > MAX_USER_AGENT) {
      int cut =
          Character.isHighSurrogate(userAgent.charAt(MAX_USER_AGENT - 1))
              ? MAX_USER_AGENT - 1
              : MAX_USER_AGENT; // N8: never split a surrogate pair
      userAgent = userAgent.substring(0, cut);
    }
  }
}
