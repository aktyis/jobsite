package org.jobsite.identityaccess.domain.service;

import java.time.Instant;
import org.jobsite.buildingblocks.sharedkernel.UserAccountId;
import org.jobsite.identityaccess.domain.model.OtpChallenge;
import org.jobsite.identityaccess.domain.model.OtpChallengeId;
import org.jobsite.identityaccess.domain.model.OtpCode;
import org.jobsite.identityaccess.domain.model.OtpPurpose;
import org.jobsite.identityaccess.domain.policy.OtpPolicy;
import org.jobsite.identityaccess.domain.port.OtpCodeGenerator;
import org.jobsite.identityaccess.domain.port.SecretHasher;

/** Issues SMS-code challenges (package §7): the plain code goes only to the message sender. */
public final class OtpChallengeFactory {

  /**
   * A new challenge and its plain code.
   *
   * @param challenge the OPEN challenge holding the hash
   * @param code the plain code, only for {@code IdentityMessageSender}
   */
  public record IssuedChallenge(OtpChallenge challenge, OtpCode code) {}

  private OtpChallengeFactory() {}

  public static IssuedChallenge issue(
      OtpChallengeId id,
      UserAccountId account,
      OtpPurpose purpose,
      OtpPolicy policy,
      OtpCodeGenerator codes,
      SecretHasher hasher,
      Instant now) {
    OtpCode code = codes.generate();
    OtpChallenge challenge =
        OtpChallenge.issue(
            id,
            account,
            purpose,
            hasher.hash(code.value()),
            now,
            policy.ttlOf(purpose),
            policy.maxAttempts());
    return new IssuedChallenge(challenge, code);
  }
}
