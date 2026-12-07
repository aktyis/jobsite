package org.jobsite.identityaccess.infrastructure.persistence;

import jakarta.persistence.EntityManager;
import jakarta.persistence.EntityManagerFactory;
import java.util.List;
import java.util.Optional;
import org.jobsite.buildingblocks.sharedkernel.UserAccountId;
import org.jobsite.identityaccess.domain.model.SessionEndReason;
import org.jobsite.identityaccess.domain.model.SessionId;
import org.jobsite.identityaccess.domain.model.UserSession;
import org.jobsite.identityaccess.domain.repository.UserSessionRepository;
import org.springframework.orm.jpa.SharedEntityManagerCreator;

/** JPA implementation of {@link UserSessionRepository}; writes are flushed at once. */
public class JpaUserSessionRepository implements UserSessionRepository {

  private final EntityManager em;

  public JpaUserSessionRepository(EntityManagerFactory emf) {
    this.em = SharedEntityManagerCreator.createSharedEntityManager(emf);
  }

  @Override
  public Optional<UserSession> findById(SessionId id) {
    return Optional.ofNullable(em.find(UserSessionJpaEntity.class, id.value()))
        .map(JpaUserSessionRepository::toDomain);
  }

  @Override
  public List<UserSession> findOpenOf(UserAccountId account) {
    return em
        .createQuery(
            "select s from IdentityAccessUserSession s where s.userAccountId = :u"
                + " and s.endedAt is null order by s.createdAt",
            UserSessionJpaEntity.class)
        .setParameter("u", account.value())
        .getResultList()
        .stream()
        .map(JpaUserSessionRepository::toDomain)
        .toList();
  }

  @Override
  public void save(UserSession s) {
    UserSessionJpaEntity e = em.find(UserSessionJpaEntity.class, s.id().value());
    boolean isNew = e == null;
    if (isNew) {
      e = new UserSessionJpaEntity(s.id().value());
    }
    e.userAccountId = s.userAccountId().value();
    e.createdAt = s.createdAt();
    e.lastSeenAt = s.lastSeenAt();
    e.idleExpiresAt = s.idleExpiresAt();
    e.mfaVerified = s.mfaVerified();
    e.endedAt = s.endedAt();
    e.endReason = s.endReason() == null ? null : s.endReason().name();
    if (isNew) {
      em.persist(e);
    }
    em.flush();
  }

  static UserSession toDomain(UserSessionJpaEntity e) {
    return new UserSession(
        new SessionId(e.sessionId),
        0,
        new UserAccountId(e.userAccountId),
        e.createdAt,
        e.lastSeenAt,
        e.idleExpiresAt,
        e.mfaVerified,
        e.endedAt,
        e.endReason == null ? null : SessionEndReason.valueOf(e.endReason));
  }
}
