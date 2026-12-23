package org.jobsite.matching.infratest;

import static org.mockito.Mockito.mock;

import org.jobsite.buildingblocks.infrastructure.KernelInfrastructureConfiguration;
import org.jobsite.buildingblocks.testing.PostgresTestContainer;
import org.jobsite.cvjobanalysis.contracts.api.MatchingProfileReader;
import org.jobsite.employer.contracts.api.EmployerMembershipReader;
import org.jobsite.matching.infrastructure.config.MatchingModuleConfiguration;
import org.jobsite.taxonomy.contracts.api.TaxonomyReader;
import org.springframework.boot.SpringBootConfiguration;
import org.springframework.boot.autoconfigure.EnableAutoConfiguration;
import org.springframework.boot.testcontainers.context.ImportTestcontainers;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;

/**
 * Builder-owned composition root: BC-11 with the three upstream readers as mocks. Starting it
 * proves that no module bean calls a bus, a provider or the policy while the context is built.
 */
@SpringBootConfiguration
@EnableAutoConfiguration
@ImportTestcontainers(PostgresTestContainer.class)
@Import({KernelInfrastructureConfiguration.class, MatchingModuleConfiguration.class})
public class InfraTestApplication {

  @Bean
  TaxonomyReader taxonomyReader() {
    return mock(TaxonomyReader.class);
  }

  @Bean
  EmployerMembershipReader employerMembershipReader() {
    return mock(EmployerMembershipReader.class);
  }

  @Bean
  MatchingProfileReader matchingProfileReader() {
    return mock(MatchingProfileReader.class);
  }
}
