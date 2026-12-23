package org.jobsite.employer.application;

import java.time.Clock;
import java.util.Objects;
import java.util.concurrent.Executor;
import org.jobsite.buildingblocks.application.EventPublisher;
import org.jobsite.buildingblocks.domain.IdGenerator;
import org.jobsite.employer.domain.port.DocumentStore;
import org.jobsite.employer.domain.port.GovernmentRegistry;
import org.jobsite.employer.domain.port.IdentityProvisioning;
import org.jobsite.employer.domain.port.TaxonomyReader;
import org.jobsite.employer.domain.repository.EmployerRepository;
import org.jobsite.employer.domain.repository.VerificationRequestRepository;

/** Everything the BC-05 handlers need (Foundations §5.6; seam TS-1). */
public record EmployerDependencies(
    EmployerRepository employers,
    VerificationRequestRepository verificationRequests,
    IdentityProvisioning iam,
    GovernmentRegistry registry,
    DocumentStore documents,
    TaxonomyReader taxonomy,
    Executor registryExecutor,
    EmployerSettings settings,
    Clock clock,
    IdGenerator ids,
    EventPublisher events) {

  public EmployerDependencies {
    Objects.requireNonNull(employers, "employers");
    Objects.requireNonNull(verificationRequests, "verificationRequests");
    Objects.requireNonNull(iam, "iam");
    Objects.requireNonNull(registry, "registry");
    Objects.requireNonNull(documents, "documents");
    Objects.requireNonNull(taxonomy, "taxonomy");
    Objects.requireNonNull(registryExecutor, "registryExecutor");
    Objects.requireNonNull(settings, "settings");
    Objects.requireNonNull(clock, "clock");
    Objects.requireNonNull(ids, "ids");
    Objects.requireNonNull(events, "events");
  }
}
