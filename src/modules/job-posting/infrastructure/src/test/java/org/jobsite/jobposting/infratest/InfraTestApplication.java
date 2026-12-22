package org.jobsite.jobposting.infratest;

import static org.mockito.Mockito.mock;

import org.jobsite.buildingblocks.infrastructure.KernelInfrastructureConfiguration;
import org.jobsite.buildingblocks.testing.PostgresTestContainer;
import org.jobsite.content.contracts.api.ContentQueries;
import org.jobsite.employer.contracts.api.EmployerMembershipReader;
import org.jobsite.employer.contracts.api.EmployerPublicProfileReader;
import org.jobsite.jobposting.infrastructure.config.JobPostingModuleConfiguration;
import org.jobsite.partnerintegration.infrastructure.config.PartnerIntegrationModuleConfiguration;
import org.jobsite.taxonomy.contracts.api.TaxonomyReader;
import org.springframework.boot.SpringBootConfiguration;
import org.springframework.boot.autoconfigure.EnableAutoConfiguration;
import org.springframework.boot.testcontainers.context.ImportTestcontainers;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;

/**
 * Builder-owned composition root: BC-07 and BC-08 imported together, as the host does, with the
 * upstream BC-05, BC-02 and BC-06 readers as mocks. Starting it proves that BC-08's eager {@code
 * standardSchema()} call does not close a bean cycle through BC-07's facade.
 */
@SpringBootConfiguration
@EnableAutoConfiguration
@ImportTestcontainers(PostgresTestContainer.class)
@Import({
  KernelInfrastructureConfiguration.class,
  JobPostingModuleConfiguration.class,
  PartnerIntegrationModuleConfiguration.class
})
public class InfraTestApplication {

  @Bean
  EmployerMembershipReader employerMembershipReader() {
    return mock(EmployerMembershipReader.class);
  }

  @Bean
  EmployerPublicProfileReader employerPublicProfileReader() {
    return mock(EmployerPublicProfileReader.class);
  }

  @Bean
  TaxonomyReader taxonomyReader() {
    return mock(TaxonomyReader.class);
  }

  @Bean
  ContentQueries contentQueries() {
    return mock(ContentQueries.class);
  }
}
