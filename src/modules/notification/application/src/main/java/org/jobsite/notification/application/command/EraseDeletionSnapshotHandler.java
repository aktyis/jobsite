package org.jobsite.notification.application.command;

import java.util.Objects;
import org.jobsite.buildingblocks.application.CommandHandler;
import org.jobsite.buildingblocks.domain.Result;

/** UC1 EraseDeletionSnapshot: nulls the contact data of a seeker's snapshot; idempotent. */
public final class EraseDeletionSnapshotHandler
    implements CommandHandler<EraseDeletionSnapshot, Void> {

  private final DeletionSnapshots snapshots;

  public EraseDeletionSnapshotHandler(DeletionSnapshots snapshots) {
    this.snapshots = Objects.requireNonNull(snapshots, "snapshots");
  }

  @Override
  public Class<EraseDeletionSnapshot> commandType() {
    return EraseDeletionSnapshot.class;
  }

  @Override
  public Result<Void> handle(EraseDeletionSnapshot command) {
    snapshots.erase(command.jobSeekerId());
    return Result.success();
  }
}
