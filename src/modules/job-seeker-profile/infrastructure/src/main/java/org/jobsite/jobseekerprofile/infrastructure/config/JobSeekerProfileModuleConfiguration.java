package org.jobsite.jobseekerprofile.infrastructure.config;

import com.fasterxml.jackson.databind.ObjectMapper;
import io.micrometer.core.instrument.MeterRegistry;
import java.time.Clock;
import java.util.List;
import java.util.UUID;
import org.jobsite.buildingblocks.application.CommandBus;
import org.jobsite.buildingblocks.application.HandlerSet;
import org.jobsite.buildingblocks.application.QueryBus;
import org.jobsite.buildingblocks.domain.IdGenerator;
import org.jobsite.buildingblocks.infrastructure.EventPublisherFactory;
import org.jobsite.buildingblocks.infrastructure.ModuleDescriptor;
import org.jobsite.cvjobanalysis.contracts.api.ExtractedFieldView;
import org.jobsite.cvjobanalysis.contracts.api.ParsedResumeReader;
import org.jobsite.identityaccess.contracts.api.IdentityProvider;
import org.jobsite.jobseekerprofile.application.JobSeekerProfileApplicationModule;
import org.jobsite.jobseekerprofile.application.JobSeekerProfileDependencies;
import org.jobsite.jobseekerprofile.application.process.AccountDeletionReconciler;
import org.jobsite.jobseekerprofile.application.process.DeletionMetrics;
import org.jobsite.jobseekerprofile.application.process.RetiredSkillFlagRunner;
import org.jobsite.jobseekerprofile.contracts.api.JobSeekerAdminCommands;
import org.jobsite.jobseekerprofile.contracts.api.JobSeekerAdminReader;
import org.jobsite.jobseekerprofile.contracts.api.SeekerProfileReader;
import org.jobsite.jobseekerprofile.domain.model.deletion.AccountDeletionTimeoutPolicy;
import org.jobsite.jobseekerprofile.domain.repository.AccountDeletionRepository;
import org.jobsite.jobseekerprofile.domain.repository.JobSeekerRepository;
import org.jobsite.jobseekerprofile.domain.repository.RetiredSkillTaskRepository;
import org.jobsite.jobseekerprofile.infrastructure.adapter.DocumentStoreAdapter;
import org.jobsite.jobseekerprofile.infrastructure.adapter.IdentityProviderAdapter;
import org.jobsite.jobseekerprofile.infrastructure.adapter.MicrometerDeletionMetrics;
import org.jobsite.jobseekerprofile.infrastructure.adapter.ParsedResumeReaderAdapter;
import org.jobsite.jobseekerprofile.infrastructure.adapter.SecureRandomTokenGenerator;
import org.jobsite.jobseekerprofile.infrastructure.adapter.TaxonomyReaderAdapter;
import org.jobsite.jobseekerprofile.infrastructure.messaging.AccountDeletionReconcilerScheduler;
import org.jobsite.jobseekerprofile.infrastructure.messaging.RetiredSkillFlagScheduler;
import org.jobsite.jobseekerprofile.infrastructure.persistence.JdbcAccountDeletionRepository;
import org.jobsite.jobseekerprofile.infrastructure.persistence.JdbcJobSeekerRepository;
import org.jobsite.jobseekerprofile.infrastructure.persistence.JdbcRetiredSkillTaskRepository;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.scheduling.annotation.EnableScheduling;

/**
 * Spring wiring of BC-04 (Foundations §3.1, §5.8): module descriptor, JDBC repositories on schema
 * {@code job_seeker_profile}, adapters over the upstream {@code contracts.api}, the {@link
 * HandlerSet}, the public API beans over the buses (K-47) and the two scheduled jobs.
 */
@Configuration(proxyBeanMethods = false)
@EnableScheduling
@EnableConfigurationProperties(JobSeekerProfileProperties.class)
public class JobSeekerProfileModuleConfiguration {

  @Bean
  ModuleDescriptor jobSeekerProfileModule() {
    return ModuleDescriptor.of(JobSeekerProfileModule.ID);
  }

  @Bean
  JobSeekerRepository jobSeekerProfileSeekerRepository(JdbcClient jdbc, ObjectMapper json) {
    return new JdbcJobSeekerRepository(jdbc, json);
  }

  @Bean
  AccountDeletionRepository jobSeekerProfileDeletionRepository(JdbcClient jdbc) {
    return new JdbcAccountDeletionRepository(jdbc);
  }

  @Bean
  RetiredSkillTaskRepository jobSeekerProfileRetiredSkillTaskRepository(
      JdbcClient jdbc, ObjectMapper json) {
    return new JdbcRetiredSkillTaskRepository(jdbc, json);
  }

  @Bean
  DeletionMetrics jobSeekerProfileDeletionMetrics(ObjectProvider<MeterRegistry> registry) {
    return new MicrometerDeletionMetrics(registry.getIfAvailable());
  }

  @Bean
  JobSeekerProfileDependencies jobSeekerProfileDependencies(
      JobSeekerRepository seekers,
      AccountDeletionRepository deletions,
      RetiredSkillTaskRepository tasks,
      IdentityProvider identity,
      org.jobsite.taxonomy.contracts.api.TaxonomyReader taxonomy,
      org.jobsite.documentlanguage.contracts.api.DocumentStore documents,
      ObjectProvider<ParsedResumeReader> parsedResumes,
      DeletionMetrics metrics,
      JobSeekerProfileProperties properties,
      Clock clock,
      IdGenerator ids,
      EventPublisherFactory publishers) {
    JobSeekerProfileProperties.Deletion d = properties.deletion();
    // BC-09 is not built yet: without its reader every #10 is retried by the inbox.
    ParsedResumeReader reader =
        parsedResumes.getIfAvailable(() -> JobSeekerProfileModuleConfiguration::noReader);
    return new JobSeekerProfileDependencies(
        seekers,
        deletions,
        tasks,
        new IdentityProviderAdapter(identity),
        new TaxonomyReaderAdapter(taxonomy),
        new DocumentStoreAdapter(documents),
        new ParsedResumeReaderAdapter(reader),
        new SecureRandomTokenGenerator(),
        metrics,
        new AccountDeletionTimeoutPolicy(
            d.ackTimeout(), d.retryInterval(), d.escalateAfter(), d.legalDeadline()),
        properties.publicProfileBaseUrl(),
        clock,
        ids,
        publishers.forModule(JobSeekerProfileModule.ID));
  }

  private static List<ExtractedFieldView> noReader(UUID parsedResumeId) {
    throw new IllegalStateException("no ParsedResumeReader (BC-09) in this deployment");
  }

  @Bean
  HandlerSet jobSeekerProfileHandlers(JobSeekerProfileDependencies deps) {
    return JobSeekerProfileApplicationModule.handlers(deps);
  }

  @Bean
  SeekerProfileReader seekerProfileReader(QueryBus queries) {
    return JobSeekerProfileApplicationModule.seekerProfileReader(queries);
  }

  @Bean
  JobSeekerAdminReader jobSeekerAdminReader(QueryBus queries) {
    return JobSeekerProfileApplicationModule.jobSeekerAdminReader(queries);
  }

  @Bean
  JobSeekerAdminCommands jobSeekerAdminCommands(CommandBus commands) {
    return JobSeekerProfileApplicationModule.jobSeekerAdminCommands(commands);
  }

  @Bean
  AccountDeletionReconciler jobSeekerProfileAccountDeletionReconciler(
      JobSeekerProfileDependencies deps, CommandBus commands) {
    return JobSeekerProfileApplicationModule.accountDeletionReconciler(deps, commands);
  }

  @Bean
  RetiredSkillFlagRunner jobSeekerProfileRetiredSkillFlagRunner(
      JobSeekerProfileDependencies deps, CommandBus commands) {
    return JobSeekerProfileApplicationModule.retiredSkillFlagRunner(deps, commands);
  }

  @Bean
  AccountDeletionReconcilerScheduler jobSeekerProfileReconcilerScheduler(
      AccountDeletionReconciler reconciler) {
    return new AccountDeletionReconcilerScheduler(reconciler);
  }

  @Bean
  RetiredSkillFlagScheduler jobSeekerProfileRetiredSkillFlagScheduler(
      RetiredSkillFlagRunner runner) {
    return new RetiredSkillFlagScheduler(runner);
  }
}
