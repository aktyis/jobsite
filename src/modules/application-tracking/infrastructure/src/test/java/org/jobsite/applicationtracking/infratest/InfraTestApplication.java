package org.jobsite.applicationtracking.infratest;

import static org.mockito.Mockito.mock;

import org.jobsite.applicationtracking.infrastructure.config.ApplicationTrackingModuleConfiguration;
import org.jobsite.buildingblocks.infrastructure.KernelInfrastructureConfiguration;
import org.jobsite.buildingblocks.testing.PostgresTestContainer;
import org.jobsite.documentlanguage.contracts.api.DocumentStore;
import org.jobsite.employer.contracts.api.EmployerMembershipReader;
import org.jobsite.employer.contracts.api.EmployerPublicProfileReader;
import org.jobsite.jobposting.contracts.api.JobPostingReader;
import org.jobsite.jobseekerprofile.contracts.api.SeekerProfileReader;
import org.springframework.boot.SpringBootConfiguration;
import org.springframework.boot.autoconfigure.EnableAutoConfiguration;
import org.springframework.boot.testcontainers.context.ImportTestcontainers;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;

/**
 * Builder-owned composition root: BC-13 with the five upstream readers as mocks. Starting it proves
 * that no module bean calls a bus or a provider while the context is built.
 */
@SpringBootConfiguration
@EnableAutoConfiguration
@ImportTestcontainers(PostgresTestContainer.class)
@Import({KernelInfrastructureConfiguration.class, ApplicationTrackingModuleConfiguration.class})
public class InfraTestApplication {

  @Bean
  JobPostingReader jobPostingReader() {
    return mock(JobPostingReader.class);
  }

  @Bean
  SeekerProfileReader seekerProfileReader() {
    return mock(SeekerProfileReader.class);
  }

  @Bean
  EmployerMembershipReader employerMembershipReader() {
    return mock(EmployerMembershipReader.class);
  }

  @Bean
  EmployerPublicProfileReader employerPublicProfileReader() {
    return mock(EmployerPublicProfileReader.class);
  }

  @Bean
  DocumentStore documentStore() {
    return mock(DocumentStore.class);
  }
}
