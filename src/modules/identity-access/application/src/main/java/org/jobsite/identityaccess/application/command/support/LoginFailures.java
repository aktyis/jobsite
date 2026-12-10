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

  private static final System.Logger LOG = System.getLogger(LoginFailures.class.getName());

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

  /**
   * Counts a failed attempt; may lock the account and publish {@code AccountLocked} once. The
   * account row is locked for the unit ({@code FOR UPDATE}), so parallel failures are all counted
   * (P3-BC01-CR-B2). A storage failure is logged and never reaches the caller, who answers the same
   * error as for any wrong credential.
   *
   * <p>Arch N-10: the caller's transaction must not have written or locked the account row before
   * this call; the {@code REQUIRES_NEW} unit would wait for it forever (self-deadlock).
   *
   * @return {@code true} if this failure locked the account ({@code false} also when it could not
   *     be stored)
   */
  public boolean count(
      AccessEventType type,
      UserAccountId accountId,
      String sourceIp,
      String userAgent,
      String detailCode) {
    try {
      return kit.independent()
          .run(() -> countLocked(type, accountId, sourceIp, userAgent, detailCode));
    } catch (RuntimeException e) {
      LOG.log(
          System.Logger.Level.ERROR,
          "failed login of " + accountId + " not counted: " + e.getClass().getName());
      return false;
    }
  }

  private boolean countLocked(
      AccessEventType type,
      UserAccountId accountId,
      String sourceIp,
      String userAgent,
      String detailCode) {
    kit.accessLog()
        .append(type, accountId, null, sourceIp, userAgent, AccessOutcome.FAILURE, detailCode);
    UserAccount account = kit.accounts().lockById(accountId).orElse(null);
    if (account == null) {
      return false;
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
    return locked;
  }
}
