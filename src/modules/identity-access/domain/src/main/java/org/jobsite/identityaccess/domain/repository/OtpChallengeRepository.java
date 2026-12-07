package org.jobsite.identityaccess.domain.repository;

import java.time.Instant;
import java.util.List;
import java.util.Optional;
import org.jobsite.buildingblocks.sharedkernel.UserAccountId;
import org.jobsite.identityaccess.domain.model.OtpChallenge;
import org.jobsite.identityaccess.domain.model.OtpChallengeId;
import org.jobsite.identityaccess.domain.model.OtpPurpose;

/** Issued codes and tokens (table {@code otp_challenge}). */
public interface OtpChallengeRepository {

  Optional<OtpChallenge> findById(OtpChallengeId id);

  /** The OPEN (not consumed, not invalidated) challenge of the account and purpose. */
  Optional<OtpChallenge> findOpen(UserAccountId account, OtpPurpose purpose);

  /** Challenges of the account and purpose issued at or after {@code since}. */
  List<OtpChallenge> findIssuedSince(UserAccountId account, OtpPurpose purpose, Instant since);

  void save(OtpChallenge challenge);

  void deleteAllOf(UserAccountId account);
}
