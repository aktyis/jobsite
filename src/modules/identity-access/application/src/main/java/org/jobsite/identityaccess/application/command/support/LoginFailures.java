package org.jobsite.identityaccess.application.command.support;

import java.util.Objects;
import org.jobsite.buildingblocks.sharedkernel.UserAccountId;
import org.jobsite.identityaccess.domain.model.AccessEventType;
import org.jobsite.identityaccess.domain.model.AccessOutcome;
import org.jobsite.identityaccess.domain.model.UserAccount;

/**
 * Records a failed login or MFA attempt in an {@link IndependentUnit}, so the counter, the lock,
 * the {@code AccountLocked} event and the access-log rows survive the Failure of the command
 * (INV-BC01-07, §10 VerifyMfaCode).
 */
public final class LoginFailures {

  private final IdentityToolkit kit;

  public LoginFailures(IdentityToolkit kit) {
    this.kit = Objects.requireNonNull(kit, "kit");
  }

  /** Logs a failed attempt without touching the counter (e.g. not activated, disabled). */
  public void logOnly(
      AccessEventType type,
      UserAccountId account,
      String sourceIp,
      String userAgent,
      String detailCode) {
    kit.independent()
        .run(() ->
            kit.accessLog()
                .append(
                    type, account, null, sourceIp, userAgent, AccessOutcome.FAILURE, detailCode));
  }

  /** Counts a failed attempt; may lock the account and publish {@code AccountLocked} once. */
  public void count(
      AccessEventType type,
      UserAccountId accountId,
      String sourceIp,
      String userAgent,
      String detailCode) {
    kit.independent()
        .run(() -> {
          kit.accessLog()
              .append(
                  type, accountId, null, sourceIp, userAgent, AccessOutcome.FAILURE, detailCode);
          UserAccount account = kit.accounts().claimById(accountId).orElse(null);
          if (account == null) {
            return;
          }
          boolean locked = account.recordFailedLogin(kit.settings().lockout(), kit.now());
          kit.accounts().save(account);
          if (locked) {
            kit.accessLog()
                .append(
                    AccessEventType.ACCOUNT_LOCKED,
                    accountId,
                    null,
                    sourceIp,
                    userAgent,
                    AccessOutcome.SUCCESS,
                    null);
            DomainEventTranslator.publish(account, kit.events());
          }
        });
  }
}
