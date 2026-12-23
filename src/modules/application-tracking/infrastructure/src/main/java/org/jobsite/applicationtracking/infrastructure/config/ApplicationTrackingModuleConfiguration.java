package org.jobsite.applicationtracking.infrastructure.config;

import java.time.Clock;
import org.jobsite.applicationtracking.application.ApplicationTrackingApplicationModule;
import org.jobsite.applicationtracking.application.ApplicationTrackingDependencies;
import org.jobsite.applicationtracking.application.ApplicationTrackingSettings;
import org.jobsite.applicationtracking.application.process.ApplicationClosureWorker;
import org.jobsite.applicationtracking.contracts.api.ApplicationReader;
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
import org.jobsite.applicationtracking.infrastructure.adapter.ApplicationReaderFacade;
import org.jobsite.applicationtracking.infrastructure.adapter.EmployerMembershipPortAdapter;
import org.jobsite.applicationtracking.infrastructure.adapter.EmployerNamePortAdapter;
import org.jobsite.applicationtracking.infrastructure.adapter.JobPostingPortAdapter;
import org.jobsite.applicationtracking.infrastructure.adapter.ResumeLinkPortAdapter;
import org.jobsite.applicationtracking.infrastructure.adapter.SeekerProfileSnapshotPortAdapter;
import org.jobsite.applicationtracking.infrastructure.messaging.ApplicationClosureScheduler;
import org.jobsite.applicationtracking.infrastructure.persistence.JdbcApplicantVisibilityRepository;
import org.jobsite.applicationtracking.infrastructure.persistence.JdbcApplicationReadRepository;
import org.jobsite.applicationtracking.infrastructure.persistence.JdbcApplicationRepository;
import org.jobsite.applicationtracking.infrastructure.persistence.JdbcPendingJobClosureRepository;
import org.jobsite.applicationtracking.infrastructure.persistence.JdbcProfileSnapshotRepository;
import org.jobsite.applicationtracking.infrastructure.persistence.JdbcPurgedSeekerRepository;
import org.jobsite.applicationtracking.infrastructure.persistence.JdbcSeekerLock;
import org.jobsite.buildingblocks.application.CommandBus;
import org.jobsite.buildingblocks.application.HandlerSet;
import org.jobsite.buildingblocks.application.QueryBus;
import org.jobsite.buildingblocks.domain.IdGenerator;
import org.jobsite.buildingblocks.infrastructure.EventPublisherFactory;
import org.jobsite.buildingblocks.infrastructure.ModuleDescriptor;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Import;
import org.springframework.jdbc.core.simple.JdbcClient;

/**
 * Spring wiring of BC-13: module descriptor (Flyway schema application_tracking), JDBC
 * repositories, adapters onto BC-03, BC-04, BC-05 and BC-07 (resolved at call time), the handler
 * set, the {@code ApplicationReader} facade and the closure worker with its scheduler. No bean
 * calls a bus or a provider in its constructor.
 */
@Configuration(proxyBeanMethods = false)
@EnableConfigurationProperties(ApplicationTrackingProperties.class)
@Import({
  JobPostingPortAdapter.class,
  SeekerProfileSnapshotPortAdapter.class,
  EmployerMembershipPortAdapter.class,
  EmployerNamePortAdapter.class,
  ResumeLinkPortAdapter.class
})
public class ApplicationTrackingModuleConfiguration {

  @Bean
  ModuleDescriptor applicationTrackingModule() {
    return ModuleDescriptor.of(ApplicationTrackingModule.ID);
  }

  @Bean
  ApplicationRepository applicationTrackingApplicationRepository(JdbcClient jdbc) {
    return new JdbcApplicationRepository(jdbc);
  }

  @Bean
  ProfileSnapshotRepository applicationTrackingSnapshotRepository(JdbcClient jdbc) {
    return new JdbcProfileSnapshotRepository(jdbc);
  }

  @Bean
  PendingJobClosureRepository applicationTrackingClosureRepository(JdbcClient jdbc) {
    return new JdbcPendingJobClosureRepository(jdbc);
  }

  @Bean
  ApplicantVisibilityRepository applicationTrackingVisibilityRepository(JdbcClient jdbc) {
    return new JdbcApplicantVisibilityRepository(jdbc);
  }

  @Bean
  PurgedSeekerRepository applicationTrackingPurgedSeekerRepository(JdbcClient jdbc) {
    return new JdbcPurgedSeekerRepository(jdbc);
  }

  @Bean
  ApplicationReadRepository applicationTrackingReadRepository(JdbcClient jdbc) {
    return new JdbcApplicationReadRepository(jdbc);
  }

  @Bean
  SeekerLock applicationTrackingSeekerLock(JdbcClient jdbc) {
    return new JdbcSeekerLock(jdbc);
  }

  @Bean
  ApplicationTrackingSettings applicationTrackingSettings(ApplicationTrackingProperties p) {
    return new ApplicationTrackingSettings(p.resumeLinkTtl(), p.closure().batch());
  }

  @Bean
  ApplicationTrackingDependencies applicationTrackingDependencies(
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
      EventPublisherFactory publishers,
      ApplicantVisibilityRepository visibility,
      PurgedSeekerRepository purgedSeekers,
      ApplicationReadRepository reads,
      SeekerLock seekerLock) {
    return new ApplicationTrackingDependencies(
        applications,
        snapshots,
        closures,
        jobs,
        profiles,
        memberships,
        employerNames,
        resumeLinks,
        clock,
        ids,
        publishers.forModule(ApplicationTrackingModule.ID),
        visibility,
        purgedSeekers,
        reads,
        seekerLock);
  }

  @Bean
  HandlerSet applicationTrackingHandlers(
      ApplicationTrackingDependencies deps, ApplicationTrackingSettings settings) {
    return ApplicationTrackingApplicationModule.handlers(deps, settings);
  }

  @Bean
  ApplicationReader applicationTrackingReader(QueryBus queries) {
    return new ApplicationReaderFacade(queries);
  }

  @Bean
  ApplicationClosureWorker applicationTrackingClosureWorker(
      ApplicationTrackingDependencies deps,
      CommandBus commands,
      ApplicationTrackingSettings settings) {
    return ApplicationTrackingApplicationModule.closureWorker(deps, commands, settings);
  }

  @Bean
  ApplicationClosureScheduler applicationTrackingClosureScheduler(
      ApplicationClosureWorker worker, ApplicationTrackingProperties p) {
    return new ApplicationClosureScheduler(worker, p.closure().delay()) {
      @Override
      public synchronized void start() {
        if (p.closure().enabled()) {
          super.start();
        }
      }
    };
  }
}
