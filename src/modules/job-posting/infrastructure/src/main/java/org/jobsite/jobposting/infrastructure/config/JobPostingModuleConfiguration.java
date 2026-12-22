package org.jobsite.jobposting.infrastructure.config;

import com.fasterxml.jackson.databind.ObjectMapper;
import io.micrometer.core.instrument.MeterRegistry;
import java.time.Clock;
import org.jobsite.buildingblocks.application.CommandBus;
import org.jobsite.buildingblocks.application.HandlerSet;
import org.jobsite.buildingblocks.application.QueryBus;
import org.jobsite.buildingblocks.domain.IdGenerator;
import org.jobsite.buildingblocks.infrastructure.EventPublisherFactory;
import org.jobsite.buildingblocks.infrastructure.ModuleDescriptor;
import org.jobsite.employer.contracts.api.EmployerMembershipReader;
import org.jobsite.employer.contracts.api.EmployerPublicProfileReader;
import org.jobsite.jobposting.application.JobPostingApplicationModule;
import org.jobsite.jobposting.application.JobPostingDependencies;
import org.jobsite.jobposting.application.JobPostingFacade;
import org.jobsite.jobposting.application.JobPostingSettings;
import org.jobsite.jobposting.application.process.EmployerPostingPauseWorker;
import org.jobsite.jobposting.application.process.JobExpiryRunner;
import org.jobsite.jobposting.application.process.RetiredCodeFlagWorker;
import org.jobsite.jobposting.application.query.JsonLdSerializer;
import org.jobsite.jobposting.application.subscriber.ImportRejectionMetrics;
import org.jobsite.jobposting.domain.port.EmployerMembershipPort;
import org.jobsite.jobposting.domain.port.EmployerNamePort;
import org.jobsite.jobposting.domain.port.TaxonomyCodeChecker;
import org.jobsite.jobposting.domain.repository.EmployerPauseTaskRepository;
import org.jobsite.jobposting.domain.repository.JobPostingRepository;
import org.jobsite.jobposting.domain.repository.RetiredCodeFlagTaskRepository;
import org.jobsite.jobposting.infrastructure.adapter.EmployerMembershipAdapter;
import org.jobsite.jobposting.infrastructure.adapter.EmployerNameAdapter;
import org.jobsite.jobposting.infrastructure.adapter.JacksonJsonLdSerializer;
import org.jobsite.jobposting.infrastructure.adapter.MicrometerImportRejectionMetrics;
import org.jobsite.jobposting.infrastructure.adapter.TaxonomyCodeCheckerAdapter;
import org.jobsite.jobposting.infrastructure.messaging.JobPostingSchedulers;
import org.jobsite.jobposting.infrastructure.persistence.JdbcEmployerPauseTaskRepository;
import org.jobsite.jobposting.infrastructure.persistence.JdbcJobPostingRepository;
import org.jobsite.jobposting.infrastructure.persistence.JdbcRetiredCodeFlagTaskRepository;
import org.jobsite.taxonomy.contracts.api.TaxonomyReader;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.jdbc.core.simple.JdbcClient;

/**
 * Spring wiring of BC-07 (Foundations §3.1, §5.8): module descriptor (Flyway schema {@code
 * job_posting}), JDBC repositories, adapters onto BC-05 and BC-02, the {@link HandlerSet}, the one
 * facade bean for the four {@code contracts.api} interfaces, the workers and their schedulers.
 */
@Configuration(proxyBeanMethods = false)
@EnableConfigurationProperties(JobPostingProperties.class)
public class JobPostingModuleConfiguration {

  @Bean
  ModuleDescriptor jobPostingModule() {
    return ModuleDescriptor.of(JobPostingModule.ID);
  }

  @Bean
  JobPostingRepository jobPostingRepository(JdbcClient jdbc) {
    return new JdbcJobPostingRepository(jdbc);
  }

  @Bean
  EmployerPauseTaskRepository jobPostingEmployerPauseTaskRepository(JdbcClient jdbc) {
    return new JdbcEmployerPauseTaskRepository(jdbc);
  }

  @Bean
  RetiredCodeFlagTaskRepository jobPostingRetiredCodeFlagTaskRepository(JdbcClient jdbc) {
    return new JdbcRetiredCodeFlagTaskRepository(jdbc);
  }

  @Bean
  EmployerMembershipPort jobPostingEmployerMembershipPort(EmployerMembershipReader reader) {
    return new EmployerMembershipAdapter(reader);
  }

  @Bean
  EmployerNamePort jobPostingEmployerNamePort(EmployerPublicProfileReader reader) {
    return new EmployerNameAdapter(reader);
  }

  @Bean
  TaxonomyCodeChecker jobPostingTaxonomyCodeChecker(TaxonomyReader reader) {
    return new TaxonomyCodeCheckerAdapter(reader);
  }

  @Bean
  JsonLdSerializer jobPostingJsonLdSerializer(ObjectMapper mapper) {
    return new JacksonJsonLdSerializer(mapper);
  }

  @Bean
  ImportRejectionMetrics jobPostingImportRejectionMetrics(ObjectProvider<MeterRegistry> registry) {
    return new MicrometerImportRejectionMetrics(registry.getIfAvailable());
  }

  @Bean
  JobPostingDependencies jobPostingDependencies(
      JobPostingRepository postings,
      EmployerPauseTaskRepository pauseTasks,
      RetiredCodeFlagTaskRepository flagTasks,
      EmployerMembershipPort memberships,
      EmployerNamePort employerNames,
      TaxonomyCodeChecker taxonomy,
      JsonLdSerializer jsonLd,
      ImportRejectionMetrics importMetrics,
      JobPostingProperties properties,
      Clock clock,
      IdGenerator ids,
      EventPublisherFactory publishers) {
    return new JobPostingDependencies(
        postings,
        pauseTasks,
        flagTasks,
        memberships,
        employerNames,
        taxonomy,
        jsonLd,
        importMetrics,
        new JobPostingSettings(
            properties.zone(),
            properties.expiry().batch(),
            properties.employerPause().batch(),
            properties.retiredCodeFlag().batch()),
        clock,
        ids,
        publishers.forModule(JobPostingModule.ID));
  }

  @Bean
  HandlerSet jobPostingHandlers(JobPostingDependencies deps) {
    return JobPostingApplicationModule.handlers(deps);
  }

  /** The four {@code contracts.api} interfaces of BC-07 (K-47) as one bean. */
  @Bean
  JobPostingFacade jobPostingFacade(CommandBus commands, QueryBus queries) {
    return JobPostingApplicationModule.facade(commands, queries);
  }

  @Bean
  JobExpiryRunner jobPostingExpiryRunner(
      JobPostingDependencies deps, CommandBus commands, QueryBus queries) {
    return JobPostingApplicationModule.expiryRunner(deps, commands, queries);
  }

  @Bean
  EmployerPostingPauseWorker jobPostingPauseWorker(
      JobPostingDependencies deps, CommandBus commands, QueryBus queries) {
    return JobPostingApplicationModule.pauseWorker(deps, commands, queries);
  }

  @Bean
  RetiredCodeFlagWorker jobPostingRetiredCodeFlagWorker(
      JobPostingDependencies deps, CommandBus commands, QueryBus queries) {
    return JobPostingApplicationModule.retiredCodeFlagWorker(deps, commands, queries);
  }

  @Bean
  JobPostingSchedulers jobPostingSchedulers(
      JobExpiryRunner expiry,
      EmployerPostingPauseWorker pause,
      RetiredCodeFlagWorker flags,
      JobPostingProperties properties) {
    return new JobPostingSchedulers(
        expiry,
        pause,
        flags,
        properties.expiry().cron(),
        properties.zone(),
        properties.employerPause().delay(),
        properties.retiredCodeFlag().delay());
  }
}
