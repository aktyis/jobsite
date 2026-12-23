package org.jobsite.backoffice.acceptance.support;

import java.util.List;
import java.util.Optional;
import org.jobsite.backoffice.domain.model.SettingKey;
import org.jobsite.backoffice.domain.model.SystemSetting;
import org.jobsite.backoffice.domain.repository.SystemSettingRepository;

/** In-memory {@code system_setting} (the setting aggregate carries its own history). */
public final class InMemorySystemSettingRepository extends MapStore<String, SystemSetting>
    implements SystemSettingRepository {

  @Override
  public Optional<SystemSetting> findByKey(SettingKey key) {
    return Optional.ofNullable(rows.get(key.value()));
  }

  @Override
  public List<SystemSetting> findAll() {
    return List.copyOf(rows.values());
  }

  @Override
  public List<SystemSetting> findByPrefix(String prefix) {
    return rows.values().stream().filter(s -> s.key().value().startsWith(prefix)).toList();
  }

  @Override
  public void save(SystemSetting setting) {
    rows.put(setting.key().value(), setting);
    countSave();
  }
}
