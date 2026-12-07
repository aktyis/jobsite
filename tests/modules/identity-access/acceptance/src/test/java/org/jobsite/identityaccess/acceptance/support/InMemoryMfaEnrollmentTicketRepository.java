package org.jobsite.identityaccess.acceptance.support;

import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import org.jobsite.identityaccess.domain.model.MfaEnrollmentTicket;
import org.jobsite.identityaccess.domain.repository.MfaEnrollmentTicketRepository;

/** Fake {@link MfaEnrollmentTicketRepository}: a map by ticket id. */
public final class InMemoryMfaEnrollmentTicketRepository implements MfaEnrollmentTicketRepository {

  private final Map<UUID, MfaEnrollmentTicket> byId = new LinkedHashMap<>();

  @Override
  public synchronized Optional<MfaEnrollmentTicket> findById(UUID ticketId) {
    return Optional.ofNullable(byId.get(ticketId));
  }

  @Override
  public synchronized void save(MfaEnrollmentTicket ticket) {
    byId.put(ticket.ticketId(), ticket);
  }
}
