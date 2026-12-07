package org.jobsite.taxonomy.infrastructure.config;

import static org.jobsite.taxonomy.infrastructure.persistence.PersistenceTranslation.translating;

import com.fasterxml.jackson.databind.ObjectMapper;
import jakarta.persistence.EntityManager;
import jakarta.persistence.EntityManagerFactory;
import java.time.Clock;
import org.jobsite.buildingblocks.application.CommandBus;
import org.jobsite.buildingblocks.application.HandlerSet;
import org.jobsite.buildingblocks.application.QueryBus;
import org.jobsite.buildingblocks.domain.IdGenerator;
import org.jobsite.buildingblocks.infrastructure.EventPublisherFactory;
import org.jobsite.buildingblocks.infrastructure.ModuleDescriptor;
import org.jobsite.taxonomy.application.TaxonomyApplicationModule;
import org.jobsite.taxonomy.application.TaxonomyDependencies;
import org.jobsite.taxonomy.contracts.api.TaxonomyAdministration;
import org.jobsite.taxonomy.contracts.api.TaxonomyReader;
import org.jobsite.taxonomy.domain.repository.OccupationRepository;
import org.jobsite.taxonomy.domain.repository.ReferenceListRepository;
import org.jobsite.taxonomy.domain.repository.SkillRepository;
import org.jobsite.taxonomy.domain.repository.TaxonomyChangeSetRepository;
import org.jobsite.taxonomy.domain.repository.TaxonomyReleaseRepository;
import org.jobsite.taxonomy.domain.repository.TrainingProgramRepository;
import org.jobsite.taxonomy.infrastructure.adapter.TransactionalTaxonomyReader;
import org.jobsite.taxonomy.infrastructure.persistence.JpaOccupationRepository;
import org.jobsite.taxonomy.infrastructure.persistence.JpaReferenceListRepository;
import org.jobsite.taxonomy.infrastructure.persistence.JpaSkillRepository;
import org.jobsite.taxonomy.infrastructure.persistence.JpaTaxonomyChangeSetRepository;
import org.jobsite.taxonomy.infrastructure.persistence.JpaTaxonomyReleaseRepository;
import org.jobsite.taxonomy.infrastructure.persistence.JpaTrainingProgramRepository;
import org.jobsite.taxonomy.infrastructure.persistence.SkillJpaEntity;
import org.springframework.boot.autoconfigure.domain.EntityScan;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.orm.jpa.SharedEntityManagerCreator;
import org.springframework.transaction.PlatformTransactionManager;

/**
 * Spring wiring of BC-02 (Foundations §3.1, §5.8): {@link ModuleDescriptor} (Flyway {@code
 * db/migration/taxonomy}, outbox/inbox polling), the JPA repositories (entities registered here,
 * TS-13) behind exception translation ({@code PersistenceTranslation}), {@link
 * TaxonomyDependencies}, the {@link HandlerSet}, and the exported {@link TaxonomyReader} and {@link
 * TaxonomyAdministration}.
 */
@Configuration(proxyBeanMethods = false)
@EntityScan(basePackageClasses = SkillJpaEntity.class)
public class TaxonomyModuleConfiguration {

  @Bean
  ModuleDescriptor taxonomyModule() {
    return ModuleDescriptor.of(TaxonomyModule.ID);
  }

  @Bean
  TaxonomyDependencies taxonomyDependencies(
      EntityManagerFactory emf,
      ObjectMapper objectMapper,
      Clock clock,
      IdGenerator ids,
      EventPublisherFactory publishers) {
    EntityManager em = SharedEntityManagerCreator.createSharedEntityManager(emf);
    return new TaxonomyDependencies(
        translating(new JpaSkillRepository(em), SkillRepository.class),
        translating(new JpaOccupationRepository(em), OccupationRepository.class),
        translating(new JpaTrainingProgramRepository(em), TrainingProgramRepository.class),
        translating(
            new JpaReferenceListRepository(em, objectMapper), ReferenceListRepository.class),
        translating(
            new JpaTaxonomyChangeSetRepository(em, objectMapper),
            TaxonomyChangeSetRepository.class),
        translating(new JpaTaxonomyReleaseRepository(em), TaxonomyReleaseRepository.class),
        clock,
        ids,
        publishers.forModule(TaxonomyModule.ID));
  }

  @Bean
  HandlerSet taxonomyHandlers(TaxonomyDependencies dependencies) {
    return TaxonomyApplicationModule.handlers(dependencies);
  }

  @Bean
  TaxonomyReader taxonomyReader(
      TaxonomyDependencies dependencies, PlatformTransactionManager transactions) {
    return new TransactionalTaxonomyReader(
        TaxonomyApplicationModule.reader(dependencies), transactions);
  }

  @Bean
  TaxonomyAdministration taxonomyAdministration(CommandBus commandBus, QueryBus queryBus) {
    return TaxonomyApplicationModule.administration(commandBus, queryBus);
  }
}
