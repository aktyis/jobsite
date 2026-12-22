package org.jobsite.partnerintegration.application;

import java.time.Clock;
import java.util.Objects;
import org.jobsite.buildingblocks.application.EventPublisher;
import org.jobsite.buildingblocks.domain.IdGenerator;
import org.jobsite.partnerintegration.domain.port.JobSchemaCompliancePort;
import org.jobsite.partnerintegration.domain.port.OnboardingGuideLink;
import org.jobsite.partnerintegration.domain.port.PartnerJobFeed;
import org.jobsite.partnerintegration.domain.repository.ExternalJobReferenceRepository;
import org.jobsite.partnerintegration.domain.repository.ImportRunRepository;
import org.jobsite.partnerintegration.domain.repository.PartnerJobSiteRepository;

/** Everything the BC-08 handlers need (Foundations §5.6; seam TS-1). */
public record PartnerIntegrationDependencies(
    PartnerJobSiteRepository partners,
    ExternalJobReferenceRepository references,
    ImportRunRepository runs,
    JobSchemaCompliancePort compliance,
    OnboardingGuideLink guide,
    PartnerJobFeed feed,
    PartnerIntegrationSettings settings,
    Clock clock,
    IdGenerator ids,
    EventPublisher events) {

  public PartnerIntegrationDependencies {
    Objects.requireNonNull(partners, "partners");
    Objects.requireNonNull(references, "references");
    Objects.requireNonNull(runs, "runs");
    Objects.requireNonNull(compliance, "compliance");
    Objects.requireNonNull(guide, "guide");
    Objects.requireNonNull(feed, "feed");
    Objects.requireNonNull(settings, "settings");
    Objects.requireNonNull(clock, "clock");
    Objects.requireNonNull(ids, "ids");
    Objects.requireNonNull(events, "events");
  }
}
