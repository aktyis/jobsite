package org.jobsite.identityaccess.infrastructure.persistence;

import jakarta.persistence.EntityManager;
import jakarta.persistence.EntityManagerFactory;
import java.util.Optional;
import java.util.UUID;
import org.jobsite.buildingblocks.sharedkernel.UserAccountId;
import org.jobsite.identityaccess.domain.model.MfaEnrollmentTicket;
import org.jobsite.identityaccess.domain.repository.MfaEnrollmentTicketRepository;
import org.springframework.orm.jpa.SharedEntityManagerCreator;

/** JPA implementation of {@link MfaEnrollmentTicketRepository}; writes are flushed at once. */
public class JpaMfaEnrollmentTicketRepository implements MfaEnrollmentTicketRepository {

  private final EntityManager em;

  public JpaMfaEnrollmentTicketRepository(EntityManagerFactory emf) {
    this.em = SharedEntityManagerCreator.createSharedEntityManager(emf);
  }

  @Override
  public Optional<MfaEnrollmentTicket> findById(UUID ticketId) {
    return Optional.ofNullable(em.find(MfaEnrollmentTicketJpaEntity.class, ticketId))
        .map(e ->
            new MfaEnrollmentTicket(
                e.ticketId,
                new UserAccountId(e.userAccountId),
                e.tokenHash,
                e.issuedAt,
                e.expiresAt,
                e.consumedAt));
  }

  @Override
  public void save(MfaEnrollmentTicket t) {
    MfaEnrollmentTicketJpaEntity e = em.find(MfaEnrollmentTicketJpaEntity.class, t.ticketId());
    boolean isNew = e == null;
    if (isNew) {
      e = new MfaEnrollmentTicketJpaEntity(t.ticketId());
    }
    e.userAccountId = t.userAccountId().value();
    e.tokenHash = t.tokenHash();
    e.issuedAt = t.issuedAt();
    e.expiresAt = t.expiresAt();
    e.consumedAt = t.consumedAt();
    if (isNew) {
      em.persist(e);
    }
    em.flush();
  }
}
