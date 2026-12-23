package org.jobsite.backoffice.infrastructure.config;

import io.micrometer.core.instrument.MeterRegistry;
import java.time.Clock;
import org.jobsite.backoffice.application.BackOfficeApplicationModule;
import org.jobsite.backoffice.application.BackOfficeDependencies;
import org.jobsite.backoffice.application.process.AdminFollowUpRetrier;
import org.jobsite.backoffice.application.process.VerificationQueueAgeMonitor;
import org.jobsite.backoffice.application.process.VerificationQueueMetrics;
import org.jobsite.backoffice.contracts.api.SystemSettingReader;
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
import org.jobsite.backoffice.infrastructure.adapter.ActivityReportPortAdapter;
import org.jobsite.backoffice.infrastructure.adapter.EmployerAdminPortAdapter;
import org.jobsite.backoffice.infrastructure.adapter.IdentityAdminPortAdapter;
import org.jobsite.backoffice.infrastructure.adapter.JobPostingModerationPortAdapter;
import org.jobsite.backoffice.infrastructure.adapter.JobPostingStatisticsPortAdapter;
import org.jobsite.backoffice.infrastructure.adapter.JobSeekerAdminPortAdapter;
import org.jobsite.backoffice.infrastructure.adapter.MatchingPolicyPortAdapter;
import org.jobsite.backoffice.infrastructure.adapter.MicrometerVerificationQueueMetrics;
import org.jobsite.backoffice.infrastructure.adapter.PartnerAdministrationPortAdapter;
import org.jobsite.backoffice.infrastructure.adapter.SystemSettingReaderFacade;
import org.jobsite.backoffice.infrastructure.adapter.TaxonomyAdministrationPortAdapter;
import org.jobsite.backoffice.infrastructure.adapter.VerificationOfficerPortAdapter;
import org.jobsite.backoffice.infrastructure.messaging.AdminFollowUpScheduler;
import org.jobsite.backoffice.infrastructure.messaging.VerificationQueueAgeScheduler;
import org.jobsite.backoffice.infrastructure.persistence.JdbcAdminActionLock;
import org.jobsite.backoffice.infrastructure.persistence.JdbcAdminAuditEntryRepository;
import org.jobsite.backoffice.infrastructure.persistence.JdbcAdminFollowUpRepository;
import org.jobsite.backoffice.infrastructure.persistence.JdbcModerationCaseRepository;
import org.jobsite.backoffice.infrastructure.persistence.JdbcOnboardedPartnerRepository;
import org.jobsite.backoffice.infrastructure.persistence.JdbcSystemSettingRepository;
import org.jobsite.backoffice.infrastructure.persistence.JdbcVerificationQueueRepository;
import org.jobsite.buildingblocks.application.CommandBus;
import org.jobsite.buildingblocks.application.HandlerSet;
import org.jobsite.buildingblocks.application.QueryBus;
import org.jobsite.buildingblocks.domain.IdGenerator;
import org.jobsite.buildingblocks.infrastructure.EventPublisherFactory;
import org.jobsite.buildingblocks.infrastructure.ModuleDescriptor;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Import;
import org.springframework.jdbc.core.simple.JdbcClient;

/**
 * Spring wiring of BC-14: module descriptor (Flyway schema back_office), JDBC repositories, the ten
 * adapters onto the owner modules' APIs (resolved at call time, R10), the handler set, the {@link
 * SystemSettingReader} facade, the follow-up retrier and the queue age monitor with their
 * schedulers. No bean calls a bus or an owner module in its constructor.
 */
@Configuration(proxyBeanMethods = false)
@EnableConfigurationProperties(BackOfficeProperties.class)
@Import({
  JobSeekerAdminPortAdapter.class,
  EmployerAdminPortAdapter.class,
  VerificationOfficerPortAdapter.class,
  JobPostingModerationPortAdapter.class,
  JobPostingStatisticsPortAdapter.class,
  MatchingPolicyPortAdapter.class,
  TaxonomyAdministrationPortAdapter.class,
  IdentityAdminPortAdapter.class,
  PartnerAdministrationPortAdapter.class,
  ActivityReportPortAdapter.class
})
public class BackOfficeModuleConfiguration {

  @Bean
  ModuleDescriptor backOfficeModule() {
    return ModuleDescriptor.of(BackOfficeModule.ID);
  }

  @Bean
  AdminAuditEntryRepository backOfficeAuditRepository(JdbcClient jdbc) {
    return new JdbcAdminAuditEntryRepository(jdbc);
  }

  @Bean
  SystemSettingRepository backOfficeSettingRepository(JdbcClient jdbc) {
    return new JdbcSystemSettingRepository(jdbc);
  }

  @Bean
  ModerationCaseRepository backOfficeModerationCaseRepository(JdbcClient jdbc) {
    return new JdbcModerationCaseRepository(jdbc);
  }

  @Bean
  VerificationQueueRepository backOfficeVerificationQueueRepository(JdbcClient jdbc) {
    return new JdbcVerificationQueueRepository(jdbc);
  }

  @Bean
  OnboardedPartnerRepository backOfficeOnboardedPartnerRepository(JdbcClient jdbc) {
    return new JdbcOnboardedPartnerRepository(jdbc);
  }

  @Bean
  AdminFollowUpRepository backOfficeFollowUpRepository(JdbcClient jdbc, Clock clock) {
    return new JdbcAdminFollowUpRepository(jdbc, clock);
  }

  @Bean
  AdminActionLock backOfficeActionLock(JdbcClient jdbc) {
    return new JdbcAdminActionLock(jdbc);
  }

  @Bean
  VerificationQueueMetrics backOfficeVerificationQueueMetrics(
      ObjectProvider<MeterRegistry> registry) {
    return new MicrometerVerificationQueueMetrics(registry.getIfAvailable());
  }

  @Bean
  BackOfficeDependencies backOfficeDependencies(
      AdminAuditEntryRepository audit,
      SystemSettingRepository settings,
      ModerationCaseRepository cases,
      VerificationQueueRepository queue,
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
      EventPublisherFactory publishers,
      AdminFollowUpRepository followUps,
      AdminActionLock locks) {
    return new BackOfficeDependencies(
        audit,
        settings,
        cases,
        queue,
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
        publishers.forModule(BackOfficeModule.ID),
        followUps,
        locks);
  }

  @Bean
  HandlerSet backOfficeHandlers(BackOfficeDependencies deps, BackOfficeProperties p) {
    return BackOfficeApplicationModule.handlers(deps, p.followUp().retryInterval());
  }

  @Bean
  SystemSettingReader backOfficeSettingReader(QueryBus queries) {
    return new SystemSettingReaderFacade(queries);
  }

  @Bean
  AdminFollowUpRetrier backOfficeFollowUpRetrier(
      BackOfficeDependencies deps, CommandBus commands, BackOfficeProperties p) {
    return BackOfficeApplicationModule.followUpRetrier(
        deps,
        commands,
        p.followUp().retryInterval(),
        p.followUp().giveUpAfter(),
        p.followUp().batch());
  }

  @Bean
  VerificationQueueAgeMonitor backOfficeQueueAgeMonitor(
      BackOfficeDependencies deps, VerificationQueueMetrics metrics, BackOfficeProperties p) {
    return BackOfficeApplicationModule.verificationQueueAgeMonitor(
        deps, metrics, p.verificationSlaWorkingDays());
  }

  @Bean
  AdminFollowUpScheduler backOfficeFollowUpScheduler(
      AdminFollowUpRetrier retrier, BackOfficeProperties p) {
    return new AdminFollowUpScheduler(retrier, p.followUp().retryInterval()) {
      @Override
      public synchronized void start() {
        if (p.followUp().enabled()) {
          super.start();
        }
      }
    };
  }

  @Bean
  VerificationQueueAgeScheduler backOfficeQueueAgeScheduler(
      VerificationQueueAgeMonitor monitor, BackOfficeProperties p) {
    return new VerificationQueueAgeScheduler(monitor, p.verificationAgeCheckInterval()) {
      @Override
      public synchronized void start() {
        if (p.verificationAge().enabled()) {
          super.start();
        }
      }
    };
  }
}
