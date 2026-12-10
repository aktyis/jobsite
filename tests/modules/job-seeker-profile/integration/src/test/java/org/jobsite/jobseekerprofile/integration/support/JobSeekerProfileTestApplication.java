package org.jobsite.jobseekerprofile.integration.support;

import org.jobsite.buildingblocks.infrastructure.KernelInfrastructureConfiguration;
import org.jobsite.buildingblocks.testing.PostgresTestContainer;
import org.jobsite.jobseekerprofile.api.JobSeekerProfileApiConfiguration;
import org.jobsite.jobseekerprofile.infrastructure.config.JobSeekerProfileModuleConfiguration;
import org.springframework.boot.SpringBootConfiguration;
import org.springframework.boot.autoconfigure.EnableAutoConfiguration;
import org.springframework.boot.testcontainers.context.ImportTestcontainers;
import org.springframework.context.annotation.Import;

/**
 * Test composition root of the BC-04 integration tests (Foundations §10.5): the kernel
 * infrastructure as the host imports it, {@code JobSeekerProfileModuleConfiguration}, {@code
 * JobSeekerProfileApiConfiguration} and the test beans of {@link TestPortsConfiguration} (a
 * {@code @Primary} {@code MutableClock} and in-memory stubs of the upstream {@code contracts.api}
 * interfaces BC-01 {@code IdentityProvider}, BC-02 {@code TaxonomyReader}, BC-03 {@code
 * DocumentStore} and BC-09 {@code ParsedResumeReader}) on the singleton PostgreSQL container.
 *
 * <p>This package does NOT enclose the module's packages: JPA entities and repositories must be
 * registered by {@code JobSeekerProfileModuleConfiguration} itself, as under the host.
 */
@SpringBootConfiguration
@EnableAutoConfiguration
@ImportTestcontainers(PostgresTestContainer.class)
@Import({
  KernelInfrastructureConfiguration.class,
  JobSeekerProfileModuleConfiguration.class,
  JobSeekerProfileApiConfiguration.class,
  TestPortsConfiguration.class
})
public class JobSeekerProfileTestApplication {}
