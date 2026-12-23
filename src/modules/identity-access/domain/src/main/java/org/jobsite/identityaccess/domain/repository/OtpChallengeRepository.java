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

  /**
   * Counts one wrong code atomically on the stored challenge, which is invalidated when it reaches
   * its maximum (P3-BC01-CR-B1): concurrent wrong codes are all counted and a stale copy can never
   * reopen it. Returns the stored state after the update, empty when it was no longer open. The
   * default saves {@code afterVerify} (single-threaded test doubles). Production adapters must
   * override it (arch N-9): the default is not atomic and exists only for single-threaded test
   * doubles.
   */
  default Optional<OtpChallenge> recordFailedAttempt(OtpChallenge afterVerify, Instant now) {
    save(afterVerify);
    return Optional.of(afterVerify);
  }

  /**
   * Marks the challenge used only if it is still open in the store; {@code false} when another
   * request consumed or invalidated it first (single use, INV-BC01-05). The default saves.
   * Production adapters must override it (arch N-9): the default is not atomic and exists only for
   * single-threaded test doubles.
   */
  default boolean consumeIfOpen(OtpChallenge consumed, Instant now) {
    save(consumed);
    return true;
  }

  void deleteAllOf(UserAccountId account);
}
