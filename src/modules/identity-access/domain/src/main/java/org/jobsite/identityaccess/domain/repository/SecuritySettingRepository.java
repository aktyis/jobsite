package org.jobsite.identityaccess.domain.repository;

import java.time.Instant;
import java.util.Map;
import java.util.UUID;

/** Security settings, key to value (table {@code security_setting}, seeded by V3). */
public interface SecuritySettingRepository {

  Map<String, String> findAll();

  void upsert(String key, String value, Instant updatedAt, UUID sourceEventId);
}
