package org.jobsite.identityaccess.application.command.support;

import java.util.Objects;
import org.jobsite.buildingblocks.sharedkernel.UserAccountId;
import org.jobsite.identityaccess.domain.model.OtpChallengeId;
import org.jobsite.identityaccess.domain.model.OtpCode;
import org.jobsite.identityaccess.domain.model.OtpPurpose;
import org.jobsite.identityaccess.domain.service.OtpChallengeFactory;

/** Issues a numeric code: invalidates the open challenge of the purpose first (INV-BC01-05). */
public final class OtpIssuer {

  private final IdentityToolkit kit;

  public OtpIssuer(IdentityToolkit kit) {
    this.kit = Objects.requireNonNull(kit, "kit");
  }

  /** Invalidates every open challenge of {@code account} for {@code purpose}. */
  public void invalidateOpen(UserAccountId account, OtpPurpose purpose) {
    kit.otpChallenges()
        .findOpen(account, purpose)
        .ifPresent(open -> {
          open.invalidate(kit.now());
          kit.otpChallenges().save(open);
        });
  }

  /** A new code for {@code purpose}; the stored challenge keeps only its hash. */
  public OtpCode issue(UserAccountId account, OtpPurpose purpose) {
    invalidateOpen(account, purpose);
    OtpChallengeFactory.IssuedChallenge issued =
        OtpChallengeFactory.issue(
            new OtpChallengeId(kit.ids().newUuid()),
            account,
            purpose,
            kit.settings().otp(),
            kit.otpCodes(),
            kit.hasher(),
            kit.now());
    kit.otpChallenges().save(issued.challenge());
    return issued.code();
  }
}
