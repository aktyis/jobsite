package org.jobsite.employer.infrastructure.config;

import java.time.Clock;
import org.jobsite.buildingblocks.application.CommandBus;
import org.jobsite.buildingblocks.application.HandlerSet;
import org.jobsite.buildingblocks.application.QueryBus;
import org.jobsite.buildingblocks.domain.IdGenerator;
import org.jobsite.buildingblocks.infrastructure.EventPublisherFactory;
import org.jobsite.buildingblocks.infrastructure.ModuleDescriptor;
import org.jobsite.employer.application.EmployerApplicationModule;
import org.jobsite.employer.application.EmployerDependencies;
import org.jobsite.employer.application.EmployerFacade;
import org.jobsite.employer.application.EmployerSettings;
import org.jobsite.employer.application.process.EmployerVerificationProcess;
import org.jobsite.employer.application.process.VerificationAutoCheckWorker;
import org.jobsite.employer.application.process.VerificationStatusReconciler;
import org.jobsite.employer.domain.port.DocumentStore;
import org.jobsite.employer.domain.port.GovernmentRegistry;
import org.jobsite.employer.domain.port.IdentityProvisioning;
import org.jobsite.employer.domain.port.TaxonomyReader;
import org.jobsite.employer.domain.repository.EmployerRepository;
import org.jobsite.employer.domain.repository.VerificationRequestRepository;
import org.jobsite.employer.infrastructure.adapter.DocumentStoreAdapter;
import org.jobsite.employer.infrastructure.adapter.IdentityProvisioningAdapter;
import org.jobsite.employer.infrastructure.adapter.RegistryExecutor;
import org.jobsite.employer.infrastructure.adapter.StubGovernmentRegistry;
import org.jobsite.employer.infrastructure.adapter.TaxonomyReaderAdapter;
import org.jobsite.employer.infrastructure.messaging.VerificationSchedulers;
import org.jobsite.employer.infrastructure.persistence.JdbcEmployerRepository;
import org.jobsite.employer.infrastructure.persistence.JdbcVerificationRequestRepository;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Import;
import org.springframework.jdbc.core.simple.JdbcClient;

/**
 * Spring wiring of BC-05 (Foundations §3.1, §5.8): module descriptor (Flyway schema {@code
 * employer}), JDBC repositories, the adapters onto BC-01/02/03 (imported, constructor-injected),
 * the stub registry (TD D9), the {@link HandlerSet}, the {@code contracts.api} facades and the
 * scheduled worker and reconciler.
 */
@Configuration(proxyBeanMethods = false)
@EnableConfigurationProperties(EmployerProperties.class)
@Import({
  IdentityProvisioningAdapter.class,
  DocumentStoreAdapter.class,
  TaxonomyReaderAdapter.class
})
public class EmployerModuleConfiguration {

  @Bean
  ModuleDescriptor employerModule() {
    return ModuleDescriptor.of(EmployerModule.ID);
  }

  @Bean
  EmployerRepository employerRepository(JdbcClient jdbc) {
    return new JdbcEmployerRepository(jdbc);
  }

  @Bean
  VerificationRequestRepository employerVerificationRequestRepository(JdbcClient jdbc) {
    return new JdbcVerificationRequestRepository(jdbc);
  }

  @Bean
  GovernmentRegistry employerGovernmentRegistry(
      @Value("${jobsite.adapters.government-registry:stub}") String adapter) {
    if (!"stub".equals(adapter)) {
      throw new IllegalStateException(
          "jobsite.adapters.government-registry must be stub in Phase 1, was " + adapter);
    }
    return new StubGovernmentRegistry();
  }

  @Bean(destroyMethod = "close")
  RegistryExecutor employerRegistryExecutor(EmployerProperties properties) {
    return new RegistryExecutor(properties.verification().registryThreads());
  }

  @Bean
  EmployerDependencies employerDependencies(
      EmployerRepository employers,
      VerificationRequestRepository requests,
      IdentityProvisioning iam,
      GovernmentRegistry registry,
      DocumentStore documents,
      TaxonomyReader taxonomy,
      RegistryExecutor registryExecutor,
      EmployerProperties properties,
      Clock clock,
      IdGenerator ids,
      EventPublisherFactory publishers) {
    EmployerProperties.Verification v = properties.verification();
    return new EmployerDependencies(
        employers,
        requests,
        iam,
        registry,
        documents,
        taxonomy,
        registryExecutor.executor(),
        new EmployerSettings(
            v.registryTimeout(), v.autoCheckBatch(), v.claimLease(), properties.signedUrlTtl()),
        clock,
        ids,
        publishers.forModule(EmployerModule.ID));
  }

  @Bean
  HandlerSet employerHandlers(EmployerDependencies deps) {
    return EmployerApplicationModule.handlers(deps);
  }

  /** The six {@code contracts.api} interfaces of BC-05 (K-47) as one bean. */
  @Bean
  EmployerFacade employerFacade(CommandBus commands, QueryBus queries) {
    return EmployerApplicationModule.facade(commands, queries);
  }

  @Bean
  VerificationAutoCheckWorker employerAutoCheckWorker(
      EmployerDependencies deps, CommandBus commands, QueryBus queries) {
    return EmployerApplicationModule.autoCheckWorker(deps, commands, queries);
  }

  @Bean
  VerificationStatusReconciler employerReconciler(
      EmployerDependencies deps, CommandBus commands, QueryBus queries) {
    return EmployerApplicationModule.reconciler(deps, commands, queries);
  }

  @Bean
  EmployerVerificationProcess employerVerificationProcess(CommandBus commands) {
    return EmployerApplicationModule.verificationProcess(commands);
  }

  @Bean
  VerificationSchedulers employerVerificationSchedulers(
      VerificationAutoCheckWorker worker,
      VerificationStatusReconciler reconciler,
      EmployerProperties properties) {
    return new VerificationSchedulers(
        worker,
        reconciler,
        properties.verification().autoCheckDelay(),
        properties.verification().reconcileInterval());
  }
}
