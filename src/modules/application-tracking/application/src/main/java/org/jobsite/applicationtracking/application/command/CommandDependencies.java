package org.jobsite.applicationtracking.application.command;

import java.time.Clock;
import java.util.Objects;
import org.jobsite.applicationtracking.domain.port.EmployerMembershipPort;
import org.jobsite.applicationtracking.domain.port.EmployerNamePort;
import org.jobsite.applicationtracking.domain.port.JobPostingPort;
import org.jobsite.applicationtracking.domain.port.ResumeLinkPort;
import org.jobsite.applicationtracking.domain.port.SeekerLock;
import org.jobsite.applicationtracking.domain.port.SeekerProfileSnapshotPort;
import org.jobsite.applicationtracking.domain.repository.ApplicantVisibilityRepository;
import org.jobsite.applicationtracking.domain.repository.ApplicationReadRepository;
import org.jobsite.applicationtracking.domain.repository.ApplicationRepository;
import org.jobsite.applicationtracking.domain.repository.PendingJobClosureRepository;
import org.jobsite.applicationtracking.domain.repository.ProfileSnapshotRepository;
import org.jobsite.applicationtracking.domain.repository.PurgedSeekerRepository;
import org.jobsite.buildingblocks.application.EventPublisher;
import org.jobsite.buildingblocks.domain.IdGenerator;

/**
 * The collaborators of the command handlers; the root record converts into it (no package cycle,
 * R13).
 */
public record CommandDependencies(
    ApplicationRepository applications,
    ProfileSnapshotRepository snapshots,
    PendingJobClosureRepository closures,
    JobPostingPort jobs,
    SeekerProfileSnapshotPort profiles,
    EmployerMembershipPort memberships,
    EmployerNamePort employerNames,
    ResumeLinkPort resumeLinks,
    Clock clock,
    IdGenerator ids,
    EventPublisher events,
    ApplicantVisibilityRepository visibility,
    PurgedSeekerRepository purgedSeekers,
    ApplicationReadRepository reads,
    SeekerLock seekerLock) {

  public CommandDependencies {
    Objects.requireNonNull(applications, "applications");
    Objects.requireNonNull(snapshots, "snapshots");
    Objects.requireNonNull(closures, "closures");
    Objects.requireNonNull(jobs, "jobs");
    Objects.requireNonNull(profiles, "profiles");
    Objects.requireNonNull(memberships, "memberships");
    Objects.requireNonNull(employerNames, "employerNames");
    Objects.requireNonNull(resumeLinks, "resumeLinks");
    Objects.requireNonNull(clock, "clock");
    Objects.requireNonNull(ids, "ids");
    Objects.requireNonNull(events, "events");
    Objects.requireNonNull(visibility, "visibility");
    Objects.requireNonNull(purgedSeekers, "purgedSeekers");
    Objects.requireNonNull(reads, "reads");
    Objects.requireNonNull(seekerLock, "seekerLock");
  }
}
