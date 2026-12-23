package org.jobsite.backoffice.application.subscriber;

import java.util.UUID;
import org.jobsite.backoffice.application.command.AdminActionExecutor;
import org.jobsite.backoffice.application.command.AuditWriteFailedException;
import org.jobsite.backoffice.domain.model.ActionOutcome;
import org.jobsite.backoffice.domain.model.AdminAction;
import org.jobsite.backoffice.domain.model.AdminAuditEntry;
import org.jobsite.backoffice.domain.model.AdminAuditEntryId;
import org.jobsite.backoffice.domain.model.AuditSource;
import org.jobsite.backoffice.domain.model.AuditTargetType;
import org.jobsite.backoffice.domain.model.BackOfficeErrors;
import org.jobsite.backoffice.domain.port.AdminActionLock;
import org.jobsite.backoffice.domain.repository.AdminAuditEntryRepository;
import org.jobsite.buildingblocks.application.IntegrationEventHandler;
import org.jobsite.buildingblocks.contracts.EventEnvelope;
import org.jobsite.buildingblocks.domain.IdGenerator;
import org.jobsite.buildingblocks.domain.Result;
import org.jobsite.matching.contracts.events.MatchingWeightsChanged;

/**
 * #18: audits a policy change that did not come through BC-14 (INV-BC14-11). The lock is taken
 * first, so this handler and an admin command for the same version cannot both write an entry:
 * whoever runs second finds the first.
 */
public final class OnMatchingWeightsChanged
    implements IntegrationEventHandler<MatchingWeightsChanged> {

  public static final String NAME = "back-office.OnMatchingWeightsChanged";

  private final AdminActionLock locks;
  private final AdminAuditEntryRepository audit;
  private final AdminActionExecutor executor;
  private final IdGenerator ids;

  public OnMatchingWeightsChanged(
      AdminActionLock locks,
      AdminAuditEntryRepository audit,
      AdminActionExecutor executor,
      IdGenerator ids) {
    this.locks = locks;
    this.audit = audit;
    this.executor = executor;
    this.ids = ids;
  }

  @Override
  public Class<MatchingWeightsChanged> eventType() {
    return MatchingWeightsChanged.class;
  }

  @Override
  public String name() {
    return NAME;
  }

  @Override
  public Result<Void> handle(EventEnvelope<MatchingWeightsChanged> envelope) {
    locks.lockMatchingPolicy();
    MatchingWeightsChanged e = envelope.payload();
    String version = String.valueOf(e.weightsVersion());
    if (audit.existsAdminCommandEntry(
            AdminAction.ADJUST_MATCHING_POLICY, AuditTargetType.MATCHING_POLICY, version)
        || audit.existsAdminCommandEntry(
            AdminAction.ROLLBACK_MATCHING_POLICY, AuditTargetType.MATCHING_POLICY, version)) {
      return Result.success();
    }
    UUID correlation = envelope.correlationId();
    AdminAuditEntry entry =
        AdminAuditEntry.record(
            new AdminAuditEntryId(ids.newUuid()),
            e.changedBy(),
            AdminAction.MATCHING_WEIGHTS_CHANGED,
            AuditTargetType.MATCHING_POLICY,
            version,
            e.reason(),
            null,
            null,
            ActionOutcome.ACCEPTED,
            null,
            AuditSource.OWNER_EVENT,
            correlation,
            envelope.occurredAt());
    try {
      executor.recordOwnerEvent(entry);
    } catch (AuditWriteFailedException ex) {
      return Result.failure(BackOfficeErrors.auditFailed());
    }
    return Result.success();
  }
}
