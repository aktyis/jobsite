package org.jobsite.partnerintegration.application.command;

import java.util.Optional;
import org.jobsite.buildingblocks.contracts.IntegrationEvent;
import org.jobsite.buildingblocks.domain.DomainEvent;
import org.jobsite.partnerintegration.contracts.events.JobImportedFromPartner;
import org.jobsite.partnerintegration.contracts.events.PartnerOnboarded;
import org.jobsite.partnerintegration.domain.event.PartnerEvent;

/** Maps the domain events of a partner to the published contracts (package §8.1). */
final class DomainEvents {

  private DomainEvents() {}

  static Optional<IntegrationEvent> map(DomainEvent event) {
    if (!(event instanceof PartnerEvent e)) {
      return Optional.empty();
    }
    return Optional.of(
        switch (e) {
          case PartnerEvent.Onboarded o ->
              new PartnerOnboarded(o.partnerId(), o.organizationName());
          case PartnerEvent.JobImported j ->
              new JobImportedFromPartner(
                  j.partnerId(),
                  j.externalJobRef(),
                  j.canonicalJob(),
                  j.sourceUrl(),
                  j.sourceName());
        });
  }
}
