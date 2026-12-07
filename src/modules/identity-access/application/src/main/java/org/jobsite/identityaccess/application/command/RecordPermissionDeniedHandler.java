package org.jobsite.identityaccess.application.command;

import java.util.Objects;
import org.jobsite.buildingblocks.application.CommandHandler;
import org.jobsite.buildingblocks.domain.Result;
import org.jobsite.identityaccess.application.command.support.IdentityToolkit;
import org.jobsite.identityaccess.domain.model.AccessEventType;
import org.jobsite.identityaccess.domain.model.AccessOutcome;

/** {@link RecordPermissionDeniedCommand} (AC-BC01-21, Q-BC01-P04). */
public final class RecordPermissionDeniedHandler
    implements CommandHandler<RecordPermissionDeniedCommand, Void> {

  private final IdentityToolkit kit;

  public RecordPermissionDeniedHandler(IdentityToolkit kit) {
    this.kit = Objects.requireNonNull(kit, "kit");
  }

  @Override
  public Class<RecordPermissionDeniedCommand> commandType() {
    return RecordPermissionDeniedCommand.class;
  }

  @Override
  public Result<Void> handle(RecordPermissionDeniedCommand c) {
    kit.accessLog()
        .append(
            AccessEventType.PERMISSION_DENIED,
            c.userAccountId(),
            null,
            c.sourceIp(),
            c.userAgent(),
            AccessOutcome.FAILURE,
            c.detailCode());
    return Result.success();
  }
}
