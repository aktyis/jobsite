package org.jobsite.backoffice.contracts.events;

import java.util.Objects;
import org.jobsite.buildingblocks.contracts.IntegrationEvent;
import org.jobsite.buildingblocks.contracts.IntegrationEventType;
import org.jobsite.buildingblocks.sharedkernel.AdminId;

/**
 * Event Map #39 SystemSettingChanged.
 *
 * <p>Published by {@code UpdateSystemSetting} when the value actually changed (BC-14 §8.1). Phase 1
 * consumers: BC-01 ({@code identity-access.*}) and BC-09 ({@code cv-job-analysis.*}), G-XQ-15.
 * Partition key = {@code settingKey}.
 *
 * @param settingKey the key, e.g. {@code identity-access.otp-expiry-minutes}
 * @param newValue the new value in canonical form
 * @param changedBy the admin who changed it
 */
@IntegrationEventType(name = "SystemSettingChanged", version = 1, aggregateType = "SystemSetting")
public record SystemSettingChanged(String settingKey, String newValue, AdminId changedBy)
    implements IntegrationEvent {

  /** Rejects missing fields. */
  public SystemSettingChanged {
    Objects.requireNonNull(settingKey, "settingKey");
    Objects.requireNonNull(newValue, "newValue");
    Objects.requireNonNull(changedBy, "changedBy");
  }

  @Override
  public String aggregateId() {
    return settingKey;
  }
}
