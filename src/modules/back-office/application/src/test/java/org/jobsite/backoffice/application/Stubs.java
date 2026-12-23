package org.jobsite.backoffice.application;

import java.lang.reflect.Proxy;
import java.time.Duration;
import java.time.Instant;
import java.util.Map;
import java.util.function.Function;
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
import org.jobsite.buildingblocks.application.CommandHandler;
import org.jobsite.buildingblocks.application.HandlerSet;
import org.jobsite.buildingblocks.application.QueryHandler;
import org.jobsite.buildingblocks.testing.MutableClock;
import org.jobsite.buildingblocks.testing.RecordingEventPublisher;
import org.jobsite.buildingblocks.testing.SequentialIdGenerator;

/** Proxy stubs of the ports: every method fails unless the test scripted it. */
final class Stubs {

  static final Instant NOW = Instant.parse("2026-12-23T09:00:00Z");

  private Stubs() {}

  @SuppressWarnings("unchecked")
  static <T> T stub(Class<T> type, Map<String, Function<Object[], Object>> answers) {
    return (T)
        Proxy.newProxyInstance(
            type.getClassLoader(),
            new Class<?>[] {type},
            (proxy, method, args) -> {
              Function<Object[], Object> answer = answers.get(method.getName());
              if (answer == null) {
                throw new UnsupportedOperationException(
                    type.getSimpleName() + "." + method.getName());
              }
              return answer.apply(args == null ? new Object[0] : args);
            });
  }

  static BackOfficeDependencies deps(
      AdminAuditEntryRepository audit,
      SystemSettingRepository settings,
      ModerationCaseRepository cases,
      JobPostingModerationPort postings,
      ActivityReportPort reports,
      RecordingEventPublisher events) {
    Map<String, Function<Object[], Object>> none = Map.of();
    return new BackOfficeDependencies(
        audit,
        settings,
        cases,
        stub(VerificationQueueRepository.class, none),
        stub(OnboardedPartnerRepository.class, none),
        stub(JobSeekerAdminPort.class, none),
        stub(EmployerAdminPort.class, none),
        stub(VerificationOfficerPort.class, none),
        postings,
        stub(JobPostingStatisticsPort.class, none),
        stub(MatchingPolicyPort.class, none),
        stub(TaxonomyAdministrationPort.class, none),
        stub(IdentityAdminPort.class, none),
        stub(PartnerAdministrationPort.class, none),
        reports,
        new MutableClock(NOW),
        new SequentialIdGenerator(),
        events,
        stub(AdminFollowUpRepository.class, none),
        stub(AdminActionLock.class, none));
  }

  @SuppressWarnings("unchecked")
  static <C extends org.jobsite.buildingblocks.application.Command<R>, R>
      CommandHandler<C, R> command(HandlerSet set, Class<C> type) {
    return (CommandHandler<C, R>)
        set.commandHandlers().stream()
            .filter(h -> h.commandType() == type)
            .findFirst()
            .orElseThrow();
  }

  @SuppressWarnings("unchecked")
  static <Q extends org.jobsite.buildingblocks.application.Query<R>, R> QueryHandler<Q, R> query(
      HandlerSet set, Class<Q> type) {
    return (QueryHandler<Q, R>)
        set.queryHandlers().stream().filter(h -> h.queryType() == type).findFirst().orElseThrow();
  }

  static Duration retry() {
    return Duration.ofMinutes(5);
  }

  static BackOfficeDependencies depsForMembers(
      AdminAuditEntryRepository audit,
      AdminFollowUpRepository followUps,
      EmployerAdminPort employers,
      IdentityAdminPort identity,
      RecordingEventPublisher events) {
    return depsForMembers(
        audit, followUps, employers, identity, events, stub(JobSeekerAdminPort.class, Map.of()));
  }

  static BackOfficeDependencies depsForMembers(
      AdminAuditEntryRepository audit,
      AdminFollowUpRepository followUps,
      EmployerAdminPort employers,
      IdentityAdminPort identity,
      RecordingEventPublisher events,
      JobSeekerAdminPort seekers) {
    Map<String, Function<Object[], Object>> none = Map.of();
    return new BackOfficeDependencies(
        audit,
        stub(SystemSettingRepository.class, none),
        stub(ModerationCaseRepository.class, none),
        stub(VerificationQueueRepository.class, none),
        stub(OnboardedPartnerRepository.class, none),
        seekers,
        employers,
        stub(VerificationOfficerPort.class, none),
        stub(JobPostingModerationPort.class, none),
        stub(JobPostingStatisticsPort.class, none),
        stub(MatchingPolicyPort.class, none),
        stub(TaxonomyAdministrationPort.class, none),
        identity,
        stub(PartnerAdministrationPort.class, none),
        stub(ActivityReportPort.class, none),
        new MutableClock(NOW),
        new SequentialIdGenerator(),
        events,
        followUps,
        stub(AdminActionLock.class, none));
  }

  static BackOfficeDependencies depsForSeeker(
      JobSeekerAdminPort seekers,
      IdentityAdminPort identity,
      AdminAuditEntryRepository audit,
      RecordingEventPublisher events) {
    return depsForMembers(
        audit,
        stub(AdminFollowUpRepository.class, Map.of()),
        stub(EmployerAdminPort.class, Map.of()),
        identity,
        events,
        seekers);
  }
}
