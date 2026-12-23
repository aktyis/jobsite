package org.jobsite.backoffice.domain.event;

import java.time.Instant;
import org.jobsite.buildingblocks.domain.DomainEvent;
import org.jobsite.buildingblocks.sharedkernel.AdminId;

/** Internal: a setting value actually changed. */
public record SystemSettingChangedDomain(
    String settingKey, String oldValue, String newValue, AdminId changedBy, Instant occurredAt)
    implements DomainEvent {}
