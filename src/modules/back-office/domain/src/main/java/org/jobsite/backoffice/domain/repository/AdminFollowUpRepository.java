package org.jobsite.backoffice.domain.repository;

import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.jobsite.backoffice.domain.model.AdminFollowUp;
import org.jobsite.backoffice.domain.model.FollowUpStatus;
import org.jobsite.backoffice.domain.model.PagedItems;

/** Deferred identity-access steps. */
public interface AdminFollowUpRepository {

  /** Inserts unless a row for the same correlation, action and target exists. */
  boolean insertIfAbsent(AdminFollowUp followUp);

  Optional<AdminFollowUp> findById(UUID id);

  List<UUID> findDueIds(Instant now, int limit);

  /** Locks and returns the row if it is still PENDING and due at {@code now}. */
  Optional<AdminFollowUp> claim(UUID id, Instant now);

  void save(AdminFollowUp followUp);

  /** Newest first; {@code status} may be null. */
  PagedItems<AdminFollowUp> page(FollowUpStatus status, int page, int size);
}
