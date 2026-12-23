package org.jobsite.backoffice.application.command;

import java.util.List;
import org.jobsite.backoffice.contracts.events.SystemSettingChanged;
import org.jobsite.backoffice.domain.model.ActionOutcome;
import org.jobsite.backoffice.domain.model.AdminAction;
import org.jobsite.backoffice.domain.model.AdminActionResult;
import org.jobsite.backoffice.domain.model.AdminAuditEntry;
import org.jobsite.backoffice.domain.model.AdminAuditEntryId;
import org.jobsite.backoffice.domain.model.AuditSource;
import org.jobsite.backoffice.domain.model.AuditTargetType;
import org.jobsite.backoffice.domain.model.BackOfficeErrors;
import org.jobsite.backoffice.domain.model.CompositeAdminActionResult;
import org.jobsite.backoffice.domain.model.ReasonPolicy;
import org.jobsite.backoffice.domain.model.SystemSetting;
import org.jobsite.backoffice.domain.policy.AdminAccessPolicy;
import org.jobsite.backoffice.domain.policy.AdminArea;
import org.jobsite.buildingblocks.application.CommandHandler;
import org.jobsite.buildingblocks.domain.Result;
import org.jobsite.buildingblocks.sharedkernel.AdminId;

/**
 * Slice S2: changes a system setting. The change, its history row, the audit entry and the events
 * #39 then #38 are one transaction (INV-BC14-04, 05, 06); the owner of the setting is BC-14 itself.
 */
public final class UpdateSystemSettingHandler
    implements CommandHandler<UpdateSystemSetting, CompositeAdminActionResult> {

  private final AdminCommandSupport support;

  public UpdateSystemSettingHandler(AdminCommandSupport support) {
    this.support = support;
  }

  @Override
  public Class<UpdateSystemSetting> commandType() {
    return UpdateSystemSetting.class;
  }

  @Override
  public Result<CompositeAdminActionResult> handle(UpdateSystemSetting c) {
    CommandDependencies d = support.deps();
    Result<Void> access = AdminAccessPolicy.check(c.actor(), AdminArea.ADMIN_ONLY);
    if (access.isFailure()) {
      return Result.failure(access.error());
    }
    String reason = null;
    if (c.reason() != null && !c.reason().isBlank()) {
      Result<String> checked = ReasonPolicy.requireReason(c.reason());
      if (checked.isFailure()) {
        return Result.failure(checked.error());
      }
      reason = checked.value();
    }
    SystemSetting setting = d.settings().findByKey(c.key()).orElse(null);
    if (setting == null) {
      return Result.failure(BackOfficeErrors.settingNotFound());
    }
    AdminId admin = AdminCommandSupport.adminOf(c.actor());
    String before = setting.value();
    var now = d.clock().instant();
    Result<Boolean> changed = setting.change(c.newValue(), admin, reason, now);
    if (changed.isFailure()) {
      return Result.failure(changed.error());
    }
    var correlationId = d.ids().newUuid();
    if (!changed.value()) {
      return Result.success(new CompositeAdminActionResult(correlationId, List.of()));
    }
    AdminAuditEntry entry =
        AdminAuditEntry.record(
            new AdminAuditEntryId(d.ids().newUuid()),
            admin,
            AdminAction.UPDATE_SYSTEM_SETTING,
            AuditTargetType.SYSTEM_SETTING,
            c.key().value(),
            reason,
            before,
            setting.value(),
            ActionOutcome.ACCEPTED,
            null,
            AuditSource.ADMIN_COMMAND,
            correlationId,
            now);
    try {
      d.settings().save(setting);
      d.events().publish(new SystemSettingChanged(c.key().value(), setting.value(), admin));
      support.executor().persist(entry);
    } catch (RuntimeException e) {
      if (AdminActionExecutor.isConflict(e)) {
        return Result.failure(BackOfficeErrors.concurrentModification());
      }
      support.executor().failed(entry, correlationId, e);
      return Result.failure(BackOfficeErrors.auditFailed());
    }
    return Result.success(
        new CompositeAdminActionResult(
            correlationId,
            List.<AdminActionResult<?>>of(
                new AdminActionResult<Void>(
                    entry.action(),
                    entry.targetId(),
                    entry.id(),
                    ActionOutcome.ACCEPTED,
                    null,
                    null,
                    null))));
  }
}
