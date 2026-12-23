package org.jobsite.notification.infratest;

import static org.mockito.Mockito.mock;

import org.jobsite.buildingblocks.infrastructure.KernelInfrastructureConfiguration;
import org.jobsite.buildingblocks.testing.PostgresTestContainer;
import org.jobsite.employer.contracts.api.EmployerMembershipReader;
import org.jobsite.identityaccess.contracts.api.ContactLookup;
import org.jobsite.jobposting.contracts.api.JobPostingReader;
import org.jobsite.notification.infrastructure.config.NotificationModuleConfiguration;
import org.springframework.boot.SpringBootConfiguration;
import org.springframework.boot.autoconfigure.EnableAutoConfiguration;
import org.springframework.boot.testcontainers.context.ImportTestcontainers;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;

/** Builder-owned composition root: BC-15 with the three upstream readers as mocks. */
@SpringBootConfiguration
@EnableAutoConfiguration
@ImportTestcontainers(PostgresTestContainer.class)
@Import({KernelInfrastructureConfiguration.class, NotificationModuleConfiguration.class})
public class InfraTestApplication {

  @Bean
  ContactLookup contactLookup() {
    return mock(ContactLookup.class);
  }

  @Bean
  EmployerMembershipReader employerMembershipReader() {
    return mock(EmployerMembershipReader.class);
  }

  @Bean
  JobPostingReader jobPostingReader() {
    return mock(JobPostingReader.class);
  }
}
