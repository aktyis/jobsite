package org.jobsite.jobdiscovery.infratest;

import static org.mockito.Mockito.mock;

import org.jobsite.buildingblocks.infrastructure.KernelInfrastructureConfiguration;
import org.jobsite.buildingblocks.testing.PostgresTestContainer;
import org.jobsite.content.contracts.api.ContentQueries;
import org.jobsite.cvjobanalysis.contracts.api.QueryUnderstanding;
import org.jobsite.documentlanguage.contracts.api.DocumentStore;
import org.jobsite.employer.contracts.api.EmployerPublicProfileReader;
import org.jobsite.jobdiscovery.infrastructure.config.JobDiscoveryModuleConfiguration;
import org.jobsite.jobposting.contracts.api.JobPostingReader;
import org.jobsite.matching.contracts.api.RankedResultsReader;
import org.jobsite.taxonomy.contracts.api.TaxonomyReader;
import org.springframework.boot.SpringBootConfiguration;
import org.springframework.boot.autoconfigure.EnableAutoConfiguration;
import org.springframework.boot.testcontainers.context.ImportTestcontainers;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;

/**
 * Builder-owned composition root: BC-12 with the seven upstream readers as mocks. Starting it
 * proves that no module bean calls a bus or an upstream while the context is built.
 */
@SpringBootConfiguration
@EnableAutoConfiguration
@ImportTestcontainers(PostgresTestContainer.class)
@Import({KernelInfrastructureConfiguration.class, JobDiscoveryModuleConfiguration.class})
public class InfraTestApplication {

  static final JobPostingReader POSTINGS = mock(JobPostingReader.class);
  static final EmployerPublicProfileReader EMPLOYERS = mock(EmployerPublicProfileReader.class);
  static final RankedResultsReader RANKED = mock(RankedResultsReader.class);
  static final QueryUnderstanding UNDERSTANDING = mock(QueryUnderstanding.class);
  static final TaxonomyReader TAXONOMY = mock(TaxonomyReader.class);
  static final DocumentStore DOCUMENTS = mock(DocumentStore.class);
  static final ContentQueries CONTENT = mock(ContentQueries.class);

  @Bean
  JobPostingReader jobPostingReader() {
    return POSTINGS;
  }

  @Bean
  EmployerPublicProfileReader employerPublicProfileReader() {
    return EMPLOYERS;
  }

  @Bean
  RankedResultsReader rankedResultsReader() {
    return RANKED;
  }

  @Bean
  QueryUnderstanding queryUnderstanding() {
    return UNDERSTANDING;
  }

  @Bean
  TaxonomyReader taxonomyReader() {
    return TAXONOMY;
  }

  @Bean
  DocumentStore documentStore() {
    return DOCUMENTS;
  }

  @Bean
  ContentQueries contentQueries() {
    return CONTENT;
  }
}
