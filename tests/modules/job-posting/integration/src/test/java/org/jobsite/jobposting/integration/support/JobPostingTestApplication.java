package org.jobsite.jobposting.integration.support;

import org.jobsite.buildingblocks.infrastructure.KernelInfrastructureConfiguration;
import org.jobsite.buildingblocks.testing.PostgresTestContainer;
import org.jobsite.jobposting.api.JobPostingApiConfiguration;
import org.jobsite.jobposting.infrastructure.config.JobPostingModuleConfiguration;
import org.springframework.boot.SpringBootConfiguration;
import org.springframework.boot.autoconfigure.EnableAutoConfiguration;
import org.springframework.boot.testcontainers.context.ImportTestcontainers;
import org.springframework.context.annotation.Import;

/**
 * Test composition root of the BC-07 integration tests (Foundations §10.5): the kernel
 * infrastructure as the host imports it, {@code JobPostingModuleConfiguration}, {@code
 * JobPostingApiConfiguration} and fakes of the upstream BC-05 / BC-02 {@code contracts.api} (plan
 * rule 13), on the singleton {@link PostgresTestContainer}.
 *
 * <p>This package does NOT enclose the module's packages: repositories, adapters, subscribers,
 * workers and schedulers must be registered by {@code JobPostingModuleConfiguration} itself.
 */
@SpringBootConfiguration
@EnableAutoConfiguration
@ImportTestcontainers(PostgresTestContainer.class)
@Import({
  KernelInfrastructureConfiguration.class,
  JobPostingModuleConfiguration.class,
  JobPostingApiConfiguration.class,
  UpstreamFakesConfiguration.class
})
public class JobPostingTestApplication {}
