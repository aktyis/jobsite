package org.jobsite.identityaccess.application.process;

import java.util.Objects;
import java.util.Optional;
import org.jobsite.buildingblocks.application.CommandHandler;
import org.jobsite.buildingblocks.domain.Result;
import org.jobsite.buildingblocks.sharedkernel.JobSeekerId;
import org.jobsite.identityaccess.application.command.support.IdentityToolkit;
import org.jobsite.identityaccess.domain.model.AccessEventType;
import org.jobsite.identityaccess.domain.model.AccountStatus;
import org.jobsite.identityaccess.domain.model.UserAccount;
import org.jobsite.jobseekerprofile.contracts.events.PurgeContext;
import org.jobsite.jobseekerprofile.contracts.events.SeekerDataPurged;

/**
 * {@link CompleteIdentityPurgeCommand} (AC-BC01-30): IdP {@code deleteUser} first (unavailable →
 * Failure, stays PURGE_PENDING, retried by the next run), then email/mobile erased, PURGED, codes
 * deleted, {@code ACCOUNT_PURGED} logged and {@code SeekerDataPurged(IAM)} published.
 */
public final class CompleteIdentityPurgeHandler
    implements CommandHandler<CompleteIdentityPurgeCommand, Void> {

  private final IdentityToolkit kit;

  public CompleteIdentityPurgeHandler(IdentityToolkit kit) {
    this.kit = Objects.requireNonNull(kit, "kit");
  }

  @Override
  public Class<CompleteIdentityPurgeCommand> commandType() {
    return CompleteIdentityPurgeCommand.class;
  }

  @Override
  public Result<Void> handle(CompleteIdentityPurgeCommand c) {
    Optional<UserAccount> found = kit.accounts().claimById(c.userAccountId());
    if (found.isEmpty() || found.get().status() != AccountStatus.PURGE_PENDING) {
      return Result.success();
    }
    UserAccount account = found.get();
    Result<Void> idp = kit.idp().deleteUser(account.id());
    if (idp.isFailure()) {
      return idp;
    }
    Result<Void> purged = account.completePurge(kit.now());
    if (purged.isFailure()) {
      return purged;
    }
    kit.accounts().save(account);
    kit.otpChallenges().deleteAllOf(account.id());
    kit.accessLog().success(AccessEventType.ACCOUNT_PURGED, account.id(), null);
    kit.events()
        .publish(
            new SeekerDataPurged(
                JobSeekerId.forUserAccount(account.id()), PurgeContext.IAM, kit.now()));
    return Result.success();
  }
}
