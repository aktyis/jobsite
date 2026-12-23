package org.jobsite.backoffice.domain.event;

import java.time.Instant;
import java.util.UUID;
import org.jobsite.buildingblocks.domain.DomainEvent;

/** Internal: an audit entry was recorded. */
public record AdminActionAudited(UUID auditEntryId, Instant occurredAt) implements DomainEvent {}
