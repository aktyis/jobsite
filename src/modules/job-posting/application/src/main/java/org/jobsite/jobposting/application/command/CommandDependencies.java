package org.jobsite.jobposting.application.command;

import java.time.Clock;
import java.time.ZoneId;
import java.util.Objects;
import org.jobsite.buildingblocks.application.EventPublisher;
import org.jobsite.buildingblocks.domain.IdGenerator;
import org.jobsite.jobposting.domain.port.EmployerMembershipPort;
import org.jobsite.jobposting.domain.port.TaxonomyCodeChecker;
import org.jobsite.jobposting.domain.repository.EmployerPauseTaskRepository;
import org.jobsite.jobposting.domain.repository.JobPostingRepository;
import org.jobsite.jobposting.domain.repository.RetiredCodeFlagTaskRepository;

/** What the command handlers need; the root module narrows its dependencies to this. */
public record CommandDependencies(
    JobPostingRepository postings,
    EmployerPauseTaskRepository pauseTasks,
    RetiredCodeFlagTaskRepository flagTasks,
    EmployerMembershipPort memberships,
    TaxonomyCodeChecker taxonomy,
    ZoneId zone,
    Clock clock,
    IdGenerator ids,
    EventPublisher events) {

  public CommandDependencies {
    Objects.requireNonNull(postings, "postings");
    Objects.requireNonNull(pauseTasks, "pauseTasks");
    Objects.requireNonNull(flagTasks, "flagTasks");
    Objects.requireNonNull(memberships, "memberships");
    Objects.requireNonNull(taxonomy, "taxonomy");
    Objects.requireNonNull(zone, "zone");
    Objects.requireNonNull(clock, "clock");
    Objects.requireNonNull(ids, "ids");
    Objects.requireNonNull(events, "events");
  }
}
