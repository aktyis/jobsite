package org.jobsite.identityaccess.application.command.support;

import java.util.Objects;
import org.jobsite.identityaccess.domain.model.SecuritySettings;
import org.jobsite.identityaccess.domain.repository.SecuritySettingRepository;

/**
 * The current security policies (package §7): read from {@code security_setting} on every call, so
 * a change applied from #39 is used by the next operation (AC-BC01-40).
 */
public final class SecuritySettingsProvider {

  private final SecuritySettingRepository settings;

  public SecuritySettingsProvider(SecuritySettingRepository settings) {
    this.settings = Objects.requireNonNull(settings, "settings");
  }

  public SecuritySettings current() {
    return SecuritySettings.from(settings.findAll());
  }
}
