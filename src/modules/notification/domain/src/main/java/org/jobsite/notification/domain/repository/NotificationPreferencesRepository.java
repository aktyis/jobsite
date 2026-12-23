package org.jobsite.notification.domain.repository;

import java.util.Optional;
import org.jobsite.buildingblocks.sharedkernel.UserAccountId;
import org.jobsite.notification.domain.model.NotificationPreferences;

/** The preferences root of a user. */
public interface NotificationPreferencesRepository {

  Optional<NotificationPreferences> find(UserAccountId user);

  /** Inserts a version-0 aggregate with no stored row, otherwise updates by version. */
  void save(NotificationPreferences preferences);

  void delete(UserAccountId user);
}
