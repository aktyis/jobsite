package org.jobsite.cvjobanalysis.infratest;

import static org.mockito.Mockito.mock;

import org.jobsite.buildingblocks.infrastructure.KernelInfrastructureConfiguration;
import org.jobsite.buildingblocks.testing.PostgresTestContainer;
import org.jobsite.cvjobanalysis.infrastructure.config.CvJobAnalysisModuleConfiguration;
import org.jobsite.documentlanguage.contracts.api.DocumentStore;
import org.jobsite.identityaccess.contracts.api.IdentityProvider;
import org.jobsite.jobseekerprofile.infrastructure.config.JobSeekerProfileModuleConfiguration;
import org.jobsite.taxonomy.contracts.api.TaxonomyReader;
import org.springframework.boot.SpringBootConfiguration;
import org.springframework.boot.autoconfigure.EnableAutoConfiguration;
import org.springframework.boot.testcontainers.context.ImportTestcontainers;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;

/**
 * Builder-owned composition root: BC-09 and BC-04 imported together, as the host does (BC-04's
 * adapter calls BC-09's {@code ParsedResumeReader}; BC-09 reads BC-04's {@code
 * SeekerProfileReader}), with BC-02 as a mock and the rest of the upstream readers absent. Starting
 * it proves that the two-way dependency does not close a bean cycle.
 */
@SpringBootConfiguration
@EnableAutoConfiguration
@ImportTestcontainers(PostgresTestContainer.class)
@Import({
  KernelInfrastructureConfiguration.class,
  JobSeekerProfileModuleConfiguration.class,
  CvJobAnalysisModuleConfiguration.class
})
public class InfraTestApplication {

  @Bean
  TaxonomyReader taxonomyReader() {
    return mock(TaxonomyReader.class);
  }

  @Bean
  IdentityProvider identityProvider() {
    return mock(IdentityProvider.class);
  }

  @Bean
  DocumentStore documentStore() {
    return mock(DocumentStore.class);
  }
}
