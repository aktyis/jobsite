package org.jobsite.identityaccess.application.command.support;

import java.time.Clock;
import java.util.Objects;
import org.jobsite.buildingblocks.domain.IdGenerator;
import org.jobsite.buildingblocks.sharedkernel.UserAccountId;
import org.jobsite.identityaccess.domain.model.AccessEventType;
import org.jobsite.identityaccess.domain.model.AccessLogEntry;
import org.jobsite.identityaccess.domain.model.AccessLogEntryId;
import org.jobsite.identityaccess.domain.model.AccessOutcome;
import org.jobsite.identityaccess.domain.model.IpAddresses;
import org.jobsite.identityaccess.domain.repository.AccessLogRepository;

/** Appends access-log rows (INV-BC01-13/14: ids, enums, time, IP, agent, error code only). */
public final class AccessLogWriter {

  private final AccessLogRepository log;
  private final Clock clock;
  private final IdGenerator ids;

  public AccessLogWriter(AccessLogRepository log, Clock clock, IdGenerator ids) {
    this.log = Objects.requireNonNull(log, "log");
    this.clock = Objects.requireNonNull(clock, "clock");
    this.ids = Objects.requireNonNull(ids, "ids");
  }

  /** A SUCCESS row for {@code account}, acted by {@code actor} (null for the user or SYSTEM). */
  public void success(AccessEventType type, UserAccountId account, UserAccountId actor) {
    append(type, account, actor, null, null, AccessOutcome.SUCCESS, null);
  }

  /** A FAILURE row for {@code account} with an error code. */
  public void failure(AccessEventType type, UserAccountId account, String detailCode) {
    append(type, account, null, null, null, AccessOutcome.FAILURE, detailCode);
  }

  /** A row with every field. */
  public void append(
      AccessEventType type,
      UserAccountId account,
      UserAccountId actor,
      String sourceIp,
      String userAgent,
      AccessOutcome outcome,
      String detailCode) {
    log.append(
        new AccessLogEntry(
            new AccessLogEntryId(ids.newUuid()),
            clock.instant(),
            type,
            account,
            actor,
            IpAddresses.parse(sourceIp),
            userAgent,
            outcome,
            detailCode));
  }
}
