package org.jobsite.backoffice.application;

import java.time.Clock;
import java.util.Objects;
import org.jobsite.backoffice.application.command.CommandDependencies;
import org.jobsite.backoffice.application.query.QueryDependencies;
import org.jobsite.backoffice.domain.port.ActivityReportPort;
import org.jobsite.backoffice.domain.port.AdminActionLock;
import org.jobsite.backoffice.domain.port.EmployerAdminPort;
import org.jobsite.backoffice.domain.port.IdentityAdminPort;
import org.jobsite.backoffice.domain.port.JobPostingModerationPort;
import org.jobsite.backoffice.domain.port.JobPostingStatisticsPort;
import org.jobsite.backoffice.domain.port.JobSeekerAdminPort;
import org.jobsite.backoffice.domain.port.MatchingPolicyPort;
import org.jobsite.backoffice.domain.port.PartnerAdministrationPort;
import org.jobsite.backoffice.domain.port.TaxonomyAdministrationPort;
import org.jobsite.backoffice.domain.port.VerificationOfficerPort;
import org.jobsite.backoffice.domain.repository.AdminAuditEntryRepository;
import org.jobsite.backoffice.domain.repository.AdminFollowUpRepository;
import org.jobsite.backoffice.domain.repository.ModerationCaseRepository;
import org.jobsite.backoffice.domain.repository.OnboardedPartnerRepository;
import org.jobsite.backoffice.domain.repository.SystemSettingRepository;
import org.jobsite.backoffice.domain.repository.VerificationQueueRepository;
import org.jobsite.buildingblocks.application.EventPublisher;
import org.jobsite.buildingblocks.domain.IdGenerator;

/**
 * Everything the BC-14 application layer needs (seam TS-1); component order is part of the seam.
 */
public record BackOfficeDependencies(
    AdminAuditEntryRepository auditEntries,
    SystemSettingRepository settings,
    ModerationCaseRepository moderationCases,
    VerificationQueueRepository verificationQueue,
    OnboardedPartnerRepository partners,
    JobSeekerAdminPort jobSeekers,
    EmployerAdminPort employers,
    VerificationOfficerPort verification,
    JobPostingModerationPort jobPostings,
    JobPostingStatisticsPort postingStatistics,
    MatchingPolicyPort matchingPolicy,
    TaxonomyAdministrationPort taxonomy,
    IdentityAdminPort identity,
    PartnerAdministrationPort partnersAdmin,
    ActivityReportPort activityReports,
    Clock clock,
    IdGenerator ids,
    EventPublisher events,
    AdminFollowUpRepository followUps,
    AdminActionLock locks) {

  public BackOfficeDependencies {
    Objects.requireNonNull(auditEntries, "auditEntries");
    Objects.requireNonNull(settings, "settings");
    Objects.requireNonNull(moderationCases, "moderationCases");
    Objects.requireNonNull(verificationQueue, "verificationQueue");
    Objects.requireNonNull(partners, "partners");
    Objects.requireNonNull(jobSeekers, "jobSeekers");
    Objects.requireNonNull(employers, "employers");
    Objects.requireNonNull(verification, "verification");
    Objects.requireNonNull(jobPostings, "jobPostings");
    Objects.requireNonNull(postingStatistics, "postingStatistics");
    Objects.requireNonNull(matchingPolicy, "matchingPolicy");
    Objects.requireNonNull(taxonomy, "taxonomy");
    Objects.requireNonNull(identity, "identity");
    Objects.requireNonNull(partnersAdmin, "partnersAdmin");
    Objects.requireNonNull(activityReports, "activityReports");
    Objects.requireNonNull(clock, "clock");
    Objects.requireNonNull(ids, "ids");
    Objects.requireNonNull(events, "events");
    Objects.requireNonNull(followUps, "followUps");
    Objects.requireNonNull(locks, "locks");
  }

  /** The same dependencies for the command handlers (own package, R13). */
  public CommandDependencies forCommands() {
    return new CommandDependencies(
        auditEntries,
        settings,
        moderationCases,
        verificationQueue,
        partners,
        jobSeekers,
        employers,
        verification,
        jobPostings,
        postingStatistics,
        matchingPolicy,
        taxonomy,
        identity,
        partnersAdmin,
        activityReports,
        clock,
        ids,
        events,
        followUps,
        locks);
  }

  /** The same dependencies for the query handlers (own package, R13). */
  public QueryDependencies forQueries() {
    return new QueryDependencies(
        auditEntries,
        settings,
        moderationCases,
        verificationQueue,
        partners,
        jobSeekers,
        employers,
        verification,
        jobPostings,
        postingStatistics,
        matchingPolicy,
        taxonomy,
        identity,
        partnersAdmin,
        activityReports,
        clock,
        ids,
        events,
        followUps,
        locks);
  }
}
