package org.jobsite.identityaccess.application.process;

import java.util.Objects;
import java.util.Optional;
import org.jobsite.buildingblocks.application.CommandHandler;
import org.jobsite.buildingblocks.domain.Result;
import org.jobsite.buildingblocks.sharedkernel.JobSeekerId;
import org.jobsite.identityaccess.application.command.support.IdentityToolkit;
import org.jobsite.identityaccess.domain.model.AccessEventType;
import org.jobsite.identityaccess.domain.model.AccountStatus;
import org.jobsite.identityaccess.domain.model.AccountType;
import org.jobsite.identityaccess.domain.model.IdentityAccessErrors;
import org.jobsite.identityaccess.domain.model.OtpPurpose;
import org.jobsite.identityaccess.domain.model.SessionEndReason;
import org.jobsite.identityaccess.domain.model.UserAccount;
import org.jobsite.jobseekerprofile.contracts.events.PurgeContext;
import org.jobsite.jobseekerprofile.contracts.events.SeekerDataPurged;

/**
 * {@link StartIdentityPurgeCommand} (AC-BC01-30, 39; R-SAGA-2): PURGE_PENDING with {@code
 * purgeDueAt = now + grace}, sessions ended, open codes invalidated, IdP user disabled and its
 * sessions revoked (IdP first, trace risk 12). Already PURGE_PENDING → no-op (grace not restarted);
 * PURGED or unknown → one {@code SeekerDataPurged(IAM)} again. The only Failure is UNAVAILABLE.
 */
public final class StartIdentityPurgeHandler
    implements CommandHandler<StartIdentityPurgeCommand, Void> {

  private static final System.Logger LOG =
      System.getLogger(StartIdentityPurgeHandler.class.getName());

  private final IdentityToolkit kit;

  public StartIdentityPurgeHandler(IdentityToolkit kit) {
    this.kit = Objects.requireNonNull(kit, "kit");
  }

  @Override
  public Class<StartIdentityPurgeCommand> commandType() {
    return StartIdentityPurgeCommand.class;
  }

  @Override
  public Result<Void> handle(StartIdentityPurgeCommand c) {
    Optional<UserAccount> found = kit.accounts().findById(c.userAccountId());
    if (found.isEmpty() || found.get().status() == AccountStatus.PURGED) {
      kit.events()
          .publish(
              new SeekerDataPurged(
                  JobSeekerId.forUserAccount(c.userAccountId()), PurgeContext.IAM, kit.now()));
      return Result.success();
    }
    UserAccount account = found.get();
    if (account.status() == AccountStatus.PURGE_PENDING) {
      return Result.success();
    }
    if (account.accountType() != AccountType.SEEKER) {
      // arch N-4: #8 names job seekers only; never purge an employer or staff account
      LOG.log(System.Logger.Level.WARNING, "#8 for non-seeker account {0} ignored", account.id());
      return Result.success();
    }
    Result<Void> idp =
        Result.firstFailure(
            kit.idp().disableUser(account.id()), kit.idp().revokeSessions(account.id()));
    if (idp.isFailure()) {
      return Result.failure(IdentityAccessErrors.providerUnavailable());
    }
    account.startPurge(kit.settings().purge(), kit.now(), c.causationEventId(), c.correlationId());
    kit.accounts().save(account);
    kit.sessions().findOpenOf(account.id()).stream()
        .filter(s -> s.end(SessionEndReason.REVOKED, kit.now()))
        .forEach(kit.sessions()::save);
    for (OtpPurpose purpose : OtpPurpose.values()) {
      kit.otpChallenges()
          .findOpen(account.id(), purpose)
          .ifPresent(open -> {
            open.invalidate(kit.now());
            kit.otpChallenges().save(open);
          });
    }
    kit.accessLog().success(AccessEventType.ACCOUNT_PURGE_STARTED, account.id(), null);
    return Result.success();
  }
}
