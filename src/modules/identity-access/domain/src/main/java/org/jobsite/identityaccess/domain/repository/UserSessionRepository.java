package org.jobsite.identityaccess.domain.repository;

import java.util.List;
import java.util.Optional;
import org.jobsite.buildingblocks.sharedkernel.UserAccountId;
import org.jobsite.identityaccess.domain.model.SessionId;
import org.jobsite.identityaccess.domain.model.UserSession;

/** Sessions (table {@code user_session}). */
public interface UserSessionRepository {

  Optional<UserSession> findById(SessionId id);

  /** Sessions of the account that have not ended. */
  List<UserSession> findOpenOf(UserAccountId account);

  /**
   * Inserts a new session or updates an existing one; an ended session is never reopened by a stale
   * copy (the store keeps the first end).
   */
  void save(UserSession session);

  /**
   * Stores the activity of a touched session only if it is still open in the store; {@code false}
   * when it was ended meanwhile (logout race, S2). The default saves. Production adapters must
   * override it (arch N-9): the default is not atomic and exists only for single-threaded test
   * doubles.
   */
  default boolean touchIfOpen(UserSession touched) {
    save(touched);
    return true;
  }
}
