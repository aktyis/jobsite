package org.jobsite.jobposting.application;

import java.time.Clock;
import java.util.Objects;
import org.jobsite.buildingblocks.application.EventPublisher;
import org.jobsite.buildingblocks.domain.IdGenerator;
import org.jobsite.jobposting.application.query.JsonLdSerializer;
import org.jobsite.jobposting.application.subscriber.ImportRejectionMetrics;
import org.jobsite.jobposting.domain.port.EmployerMembershipPort;
import org.jobsite.jobposting.domain.port.EmployerNamePort;
import org.jobsite.jobposting.domain.port.TaxonomyCodeChecker;
import org.jobsite.jobposting.domain.repository.EmployerPauseTaskRepository;
import org.jobsite.jobposting.domain.repository.JobPostingRepository;
import org.jobsite.jobposting.domain.repository.RetiredCodeFlagTaskRepository;

/** Everything the BC-07 handlers need (Foundations §5.6; seam TS-1). */
public record JobPostingDependencies(
    JobPostingRepository postings,
    EmployerPauseTaskRepository pauseTasks,
    RetiredCodeFlagTaskRepository flagTasks,
    EmployerMembershipPort memberships,
    EmployerNamePort employerNames,
    TaxonomyCodeChecker taxonomy,
    JsonLdSerializer jsonLd,
    ImportRejectionMetrics importMetrics,
    JobPostingSettings settings,
    Clock clock,
    IdGenerator ids,
    EventPublisher events) {

  public JobPostingDependencies {
    Objects.requireNonNull(postings, "postings");
    Objects.requireNonNull(pauseTasks, "pauseTasks");
    Objects.requireNonNull(flagTasks, "flagTasks");
    Objects.requireNonNull(memberships, "memberships");
    Objects.requireNonNull(employerNames, "employerNames");
    Objects.requireNonNull(taxonomy, "taxonomy");
    Objects.requireNonNull(jsonLd, "jsonLd");
    Objects.requireNonNull(importMetrics, "importMetrics");
    Objects.requireNonNull(settings, "settings");
    Objects.requireNonNull(clock, "clock");
    Objects.requireNonNull(ids, "ids");
    Objects.requireNonNull(events, "events");
  }
}
