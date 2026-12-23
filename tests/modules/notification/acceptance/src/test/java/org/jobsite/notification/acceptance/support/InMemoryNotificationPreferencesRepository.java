package org.jobsite.notification.acceptance.support;

import java.util.Optional;
import org.jobsite.buildingblocks.sharedkernel.UserAccountId;
import org.jobsite.notification.domain.model.NotificationPreferences;
import org.jobsite.notification.domain.repository.NotificationPreferencesRepository;

/** In-memory preferences root, one per user. */
public final class InMemoryNotificationPreferencesRepository
    extends MapStore<UserAccountId, NotificationPreferences>
    implements NotificationPreferencesRepository {

  @Override
  public Optional<NotificationPreferences> find(UserAccountId user) {
    return Optional.ofNullable(rows.get(user));
  }

  @Override
  public void save(NotificationPreferences preferences) {
    rows.put(preferences.userAccountId(), preferences);
    countSave();
  }

  @Override
  public void delete(UserAccountId user) {
    rows.remove(user);
  }

  // ---- test access

  public boolean contains(UserAccountId user) {
    return rows.containsKey(user);
  }
}
