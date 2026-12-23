package org.jobsite.backoffice.contracts.api;

import java.util.List;
import java.util.Optional;

/**
 * Public read API of BC-14 system settings (package §9.3). Any module may read a setting at startup
 * or on demand; changes arrive as {@code SystemSettingChanged} (#39).
 */
public interface SystemSettingReader {

  /** The setting with this key, or empty if it does not exist. */
  Optional<SystemSettingView> find(String settingKey);

  /** All settings whose key starts with the prefix, e.g. {@code "identity-access."}. */
  List<SystemSettingView> findByPrefix(String keyPrefix);
}
