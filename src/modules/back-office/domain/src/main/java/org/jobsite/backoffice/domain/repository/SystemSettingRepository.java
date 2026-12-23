package org.jobsite.backoffice.domain.repository;

import java.util.List;
import java.util.Optional;
import org.jobsite.backoffice.domain.model.SettingKey;
import org.jobsite.backoffice.domain.model.SystemSetting;

/** Store of system settings. */
public interface SystemSettingRepository {

  Optional<SystemSetting> findByKey(SettingKey key);

  List<SystemSetting> findAll();

  List<SystemSetting> findByPrefix(String prefix);

  void save(SystemSetting setting);
}
