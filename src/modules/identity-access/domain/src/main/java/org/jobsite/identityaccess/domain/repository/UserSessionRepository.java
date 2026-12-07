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

  void save(UserSession session);
}
