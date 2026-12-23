package org.jobsite.notification.application.command;

import java.util.Objects;
import java.util.Optional;
import org.jobsite.buildingblocks.application.CommandHandler;
import org.jobsite.buildingblocks.domain.Result;
import org.jobsite.buildingblocks.sharedkernel.JobSeekerId;
import org.jobsite.notification.domain.model.NotificationErrors;
import org.jobsite.notification.domain.model.NotificationPreferences;
import org.jobsite.notification.domain.model.UnsubscribeClaim;

/** US-67 AC3: the signed link of an email switches the email of that type off. */
public final class UnsubscribeHandler implements CommandHandler<Unsubscribe, Void> {

  private final CommandDependencies d;

  public UnsubscribeHandler(CommandDependencies deps) {
    this.d = Objects.requireNonNull(deps, "deps");
  }

  @Override
  public Class<Unsubscribe> commandType() {
    return Unsubscribe.class;
  }

  @Override
  public Result<Void> handle(Unsubscribe command) {
    Optional<UnsubscribeClaim> claim = d.tokens().verify(command.token());
    if (claim.isEmpty()) {
      return Result.failure(NotificationErrors.invalidToken());
    }
    d.lock().lock(claim.get().userAccountId());
    if (d.deletions()
        .findById(JobSeekerId.forUserAccount(claim.get().userAccountId()))
        .isPresent()) {
      // P07 tombstone: a deleted seeker gets no preference rows; the link is accepted silently.
      return Result.success();
    }
    NotificationPreferences prefs =
        d.preferences()
            .find(claim.get().userAccountId())
            .orElseGet(() -> NotificationPreferences.initial(claim.get().userAccountId()));
    Result<Void> changed =
        prefs.unsubscribeEmail(claim.get().type(), d.policy().row(claim.get().type()));
    if (changed.isFailure()) {
      return changed;
    }
    d.preferences().save(prefs);
    return Result.success();
  }
}
