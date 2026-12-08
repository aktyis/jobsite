package org.jobsite.identityaccess.domain.repository;

import java.util.Optional;
import java.util.UUID;
import org.jobsite.identityaccess.domain.model.MfaEnrollmentTicket;

/** First-login enrollment tickets (table {@code mfa_enrollment_ticket}). */
public interface MfaEnrollmentTicketRepository {

  Optional<MfaEnrollmentTicket> findById(UUID ticketId);

  void save(MfaEnrollmentTicket ticket);

  /**
   * Consumes the ticket only if it is unused in the store (single use). The default saves.
   * Production adapters must override it (arch N-9): the default is not atomic and exists only for
   * single-threaded test doubles.
   */
  default boolean consumeIfOpen(MfaEnrollmentTicket consumed) {
    save(consumed);
    return true;
  }
}
