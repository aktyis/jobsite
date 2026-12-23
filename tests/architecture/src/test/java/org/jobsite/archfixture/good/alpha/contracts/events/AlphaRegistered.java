package org.jobsite.archfixture.good.alpha.contracts.events;

import java.time.Instant;
import java.util.List;
import java.util.UUID;
import org.jobsite.archfixture.kernel.contracts.IntegrationEvent;
import org.jobsite.archfixture.kernel.contracts.IntegrationEventType;
import org.jobsite.archfixture.kernel.sharedkernel.UserAccountId;

@IntegrationEventType(name = "AlphaRegistered", aggregateType = "Alpha")
public record AlphaRegistered(
    String aggregateId,
    UUID alphaId,
    UserAccountId registeredBy,
    AlphaKind kind,
    List<AlphaSnapshot> snapshots,
    Instant registeredAt)
    implements IntegrationEvent {}
