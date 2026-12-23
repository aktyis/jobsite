package org.jobsite.identityaccess.acceptance.support;

import java.time.Instant;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import org.jobsite.buildingblocks.sharedkernel.UserAccountId;
import org.jobsite.identityaccess.domain.model.OtpChallenge;
import org.jobsite.identityaccess.domain.model.OtpChallengeId;
import org.jobsite.identityaccess.domain.model.OtpPurpose;
import org.jobsite.identityaccess.domain.repository.OtpChallengeRepository;

/**
 * Fake {@link OtpChallengeRepository}: a map by id. "Open" = not consumed and not invalidated (the
 * predicate of {@code ux_otp_open}); expiry is derived and left to the domain.
 */
public final class InMemoryOtpChallengeRepository implements OtpChallengeRepository {

  private final Map<OtpChallengeId, OtpChallenge> byId = new LinkedHashMap<>();

  @Override
  public synchronized Optional<OtpChallenge> findById(OtpChallengeId id) {
    return Optional.ofNullable(byId.get(id));
  }

  @Override
  public synchronized Optional<OtpChallenge> findOpen(UserAccountId account, OtpPurpose purpose) {
    return byId.values().stream()
        .filter(c -> c.userAccountId().equals(account) && c.purpose() == purpose)
        .filter(c -> c.consumedAt() == null && c.invalidatedAt() == null)
        .reduce((first, second) -> second);
  }

  @Override
  public synchronized List<OtpChallenge> findIssuedSince(
      UserAccountId account, OtpPurpose purpose, Instant since) {
    return byId.values().stream()
        .filter(c -> c.userAccountId().equals(account) && c.purpose() == purpose)
        .filter(c -> !c.issuedAt().isBefore(since))
        .toList();
  }

  @Override
  public synchronized void save(OtpChallenge challenge) {
    byId.put(challenge.id(), challenge);
  }

  @Override
  public synchronized void deleteAllOf(UserAccountId account) {
    byId.values().removeIf(c -> c.userAccountId().equals(account));
  }

  /** Challenges of one account (test inspection). */
  public synchronized List<OtpChallenge> of(UserAccountId account) {
    return byId.values().stream().filter(c -> c.userAccountId().equals(account)).toList();
  }

  /** Open challenges of one account (test inspection). */
  public synchronized List<OtpChallenge> openOf(UserAccountId account) {
    return of(account).stream()
        .filter(c -> c.consumedAt() == null && c.invalidatedAt() == null)
        .toList();
  }
}
