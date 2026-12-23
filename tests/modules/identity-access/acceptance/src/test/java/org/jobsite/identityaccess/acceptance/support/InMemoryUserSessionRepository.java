package org.jobsite.identityaccess.acceptance.support;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import org.jobsite.buildingblocks.sharedkernel.UserAccountId;
import org.jobsite.identityaccess.domain.model.SessionId;
import org.jobsite.identityaccess.domain.model.UserSession;
import org.jobsite.identityaccess.domain.repository.UserSessionRepository;

/** Fake {@link UserSessionRepository}: a map by session id. */
public final class InMemoryUserSessionRepository implements UserSessionRepository {

  private final Map<SessionId, UserSession> byId = new LinkedHashMap<>();

  @Override
  public synchronized Optional<UserSession> findById(SessionId id) {
    return Optional.ofNullable(byId.get(id));
  }

  @Override
  public synchronized List<UserSession> findOpenOf(UserAccountId account) {
    return byId.values().stream()
        .filter(s -> s.userAccountId().equals(account) && s.endedAt() == null)
        .toList();
  }

  @Override
  public synchronized void save(UserSession session) {
    byId.put(session.id(), session);
  }
}
