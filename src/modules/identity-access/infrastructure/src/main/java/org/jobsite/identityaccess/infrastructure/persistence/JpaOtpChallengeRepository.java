package org.jobsite.identityaccess.infrastructure.persistence;

import jakarta.persistence.EntityManager;
import jakarta.persistence.EntityManagerFactory;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import org.jobsite.buildingblocks.sharedkernel.UserAccountId;
import org.jobsite.identityaccess.domain.model.OtpChallenge;
import org.jobsite.identityaccess.domain.model.OtpChallengeId;
import org.jobsite.identityaccess.domain.model.OtpPurpose;
import org.jobsite.identityaccess.domain.repository.OtpChallengeRepository;
import org.springframework.orm.jpa.SharedEntityManagerCreator;

/** JPA implementation of {@link OtpChallengeRepository}; writes are flushed at once. */
public class JpaOtpChallengeRepository implements OtpChallengeRepository {

  private final EntityManager em;

  public JpaOtpChallengeRepository(EntityManagerFactory emf) {
    this.em = SharedEntityManagerCreator.createSharedEntityManager(emf);
  }

  @Override
  public Optional<OtpChallenge> findById(OtpChallengeId id) {
    return Optional.ofNullable(em.find(OtpChallengeJpaEntity.class, id.value()))
        .map(JpaOtpChallengeRepository::toDomain);
  }

  @Override
  public Optional<OtpChallenge> findOpen(UserAccountId account, OtpPurpose purpose) {
    return em
        .createQuery(
            "select c from IdentityAccessOtpChallenge c where c.userAccountId = :u"
                + " and c.purpose = :p and c.consumedAt is null and c.invalidatedAt is null",
            OtpChallengeJpaEntity.class)
        .setParameter("u", account.value())
        .setParameter("p", purpose.name())
        .getResultList()
        .stream()
        .findFirst()
        .map(JpaOtpChallengeRepository::toDomain);
  }

  @Override
  public List<OtpChallenge> findIssuedSince(
      UserAccountId account, OtpPurpose purpose, Instant since) {
    return em
        .createQuery(
            "select c from IdentityAccessOtpChallenge c where c.userAccountId = :u"
                + " and c.purpose = :p and c.issuedAt >= :s order by c.issuedAt desc",
            OtpChallengeJpaEntity.class)
        .setParameter("u", account.value())
        .setParameter("p", purpose.name())
        .setParameter("s", since)
        .getResultList()
        .stream()
        .map(JpaOtpChallengeRepository::toDomain)
        .toList();
  }

  @Override
  public void save(OtpChallenge c) {
    OtpChallengeJpaEntity e = em.find(OtpChallengeJpaEntity.class, c.id().value());
    boolean isNew = e == null;
    if (isNew) {
      e = new OtpChallengeJpaEntity(c.id().value());
    }
    e.userAccountId = c.userAccountId().value();
    e.purpose = c.purpose().name();
    e.secretHash = c.secretHash();
    e.issuedAt = c.issuedAt();
    e.expiresAt = c.expiresAt();
    e.attemptCount = c.attemptCount();
    e.maxAttempts = c.maxAttempts();
    e.consumedAt = c.consumedAt();
    e.invalidatedAt = c.invalidatedAt();
    if (isNew) {
      em.persist(e);
    }
    em.flush();
  }

  @Override
  public void deleteAllOf(UserAccountId account) {
    em.flush();
    em.createQuery("delete from IdentityAccessOtpChallenge c where c.userAccountId = :u")
        .setParameter("u", account.value())
        .executeUpdate();
    em.clear();
  }

  static OtpChallenge toDomain(OtpChallengeJpaEntity e) {
    return new OtpChallenge(
        new OtpChallengeId(e.challengeId),
        0,
        new UserAccountId(e.userAccountId),
        OtpPurpose.valueOf(e.purpose),
        e.secretHash,
        e.issuedAt,
        e.expiresAt,
        e.attemptCount,
        e.maxAttempts,
        e.consumedAt,
        e.invalidatedAt);
  }
}
