package org.jobsite.partnerintegration.infrastructure.config;

import java.time.Clock;
import org.jobsite.buildingblocks.application.CommandBus;
import org.jobsite.buildingblocks.application.HandlerSet;
import org.jobsite.buildingblocks.application.QueryBus;
import org.jobsite.buildingblocks.domain.IdGenerator;
import org.jobsite.buildingblocks.infrastructure.EventPublisherFactory;
import org.jobsite.buildingblocks.infrastructure.ModuleDescriptor;
import org.jobsite.partnerintegration.application.PartnerIntegrationApplicationModule;
import org.jobsite.partnerintegration.application.PartnerIntegrationDependencies;
import org.jobsite.partnerintegration.application.PartnerIntegrationSettings;
import org.jobsite.partnerintegration.application.process.ImportRunWorker;
import org.jobsite.partnerintegration.contracts.api.PartnerAdministrationApi;
import org.jobsite.partnerintegration.contracts.api.PartnerDirectoryReader;
import org.jobsite.partnerintegration.domain.port.JobSchemaCompliancePort;
import org.jobsite.partnerintegration.domain.port.OnboardingGuideLink;
import org.jobsite.partnerintegration.domain.port.PartnerJobFeed;
import org.jobsite.partnerintegration.domain.repository.ExternalJobReferenceRepository;
import org.jobsite.partnerintegration.domain.repository.ImportRunRepository;
import org.jobsite.partnerintegration.domain.repository.PartnerJobSiteRepository;
import org.jobsite.partnerintegration.infrastructure.adapter.CsvPartnerJobFeedAdapter;
import org.jobsite.partnerintegration.infrastructure.adapter.JobSchemaComplianceAdapter;
import org.jobsite.partnerintegration.infrastructure.adapter.OnboardingGuideLinkAdapter;
import org.jobsite.partnerintegration.infrastructure.messaging.ImportRunScheduler;
import org.jobsite.partnerintegration.infrastructure.persistence.JdbcExternalJobReferenceRepository;
import org.jobsite.partnerintegration.infrastructure.persistence.JdbcImportRunRepository;
import org.jobsite.partnerintegration.infrastructure.persistence.JdbcPartnerJobSiteRepository;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Import;
import org.springframework.jdbc.core.simple.JdbcClient;

/**
 * Spring wiring of BC-08 (Foundations §3.1, §5.8): module descriptor (Flyway schema {@code
 * partner_integration}), JDBC repositories, the adapters onto BC-06 / BC-07 and the CSV feed
 * (imported, constructor-injected), the {@link HandlerSet}, the {@code contracts.api} facades and
 * the scheduled import worker.
 */
@Configuration(proxyBeanMethods = false)
@EnableConfigurationProperties(PartnerIntegrationProperties.class)
@Import({
  JobSchemaComplianceAdapter.class,
  OnboardingGuideLinkAdapter.class,
  CsvPartnerJobFeedAdapter.class
})
public class PartnerIntegrationModuleConfiguration {

  @Bean
  ModuleDescriptor partnerIntegrationModule() {
    return ModuleDescriptor.of(PartnerIntegrationModule.ID);
  }

  @Bean
  PartnerJobSiteRepository partnerJobSiteRepository(JdbcClient jdbc) {
    return new JdbcPartnerJobSiteRepository(jdbc);
  }

  @Bean
  ExternalJobReferenceRepository externalJobReferenceRepository(JdbcClient jdbc) {
    return new JdbcExternalJobReferenceRepository(jdbc);
  }

  @Bean
  ImportRunRepository importRunRepository(JdbcClient jdbc) {
    return new JdbcImportRunRepository(jdbc);
  }

  @Bean
  PartnerIntegrationDependencies partnerIntegrationDependencies(
      PartnerJobSiteRepository partners,
      ExternalJobReferenceRepository references,
      ImportRunRepository runs,
      JobSchemaCompliancePort compliance,
      OnboardingGuideLink guide,
      PartnerJobFeed feed,
      PartnerIntegrationProperties properties,
      Clock clock,
      IdGenerator ids,
      EventPublisherFactory publishers) {
    return new PartnerIntegrationDependencies(
        partners,
        references,
        runs,
        compliance,
        guide,
        feed,
        new PartnerIntegrationSettings(
            properties.stuckAfter(), properties.maxBytes(), properties.maxRows()),
        clock,
        ids,
        publishers.forModule(PartnerIntegrationModule.ID));
  }

  @Bean
  HandlerSet partnerIntegrationHandlers(PartnerIntegrationDependencies deps) {
    return PartnerIntegrationApplicationModule.handlers(deps);
  }

  @Bean
  PartnerAdministrationApi partnerAdministrationApi(CommandBus commands) {
    return PartnerIntegrationApplicationModule.administrationApi(commands);
  }

  @Bean
  PartnerDirectoryReader partnerDirectoryReader(QueryBus queries) {
    return PartnerIntegrationApplicationModule.directoryReader(queries);
  }

  @Bean
  ImportRunWorker partnerImportRunWorker(
      PartnerIntegrationDependencies deps, CommandBus commands, QueryBus queries) {
    return PartnerIntegrationApplicationModule.importRunWorker(deps, commands, queries);
  }

  @Bean
  ImportRunScheduler partnerImportRunScheduler(
      ImportRunWorker worker, PartnerIntegrationProperties properties) {
    return new ImportRunScheduler(worker, properties.workerDelay());
  }
}
