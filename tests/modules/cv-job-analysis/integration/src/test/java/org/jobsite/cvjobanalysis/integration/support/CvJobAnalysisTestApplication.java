package org.jobsite.cvjobanalysis.integration.support;

import org.jobsite.buildingblocks.infrastructure.KernelInfrastructureConfiguration;
import org.jobsite.buildingblocks.testing.PostgresTestContainer;
import org.jobsite.cvjobanalysis.infrastructure.config.CvJobAnalysisModuleConfiguration;
import org.springframework.boot.SpringBootConfiguration;
import org.springframework.boot.autoconfigure.EnableAutoConfiguration;
import org.springframework.boot.testcontainers.context.ImportTestcontainers;
import org.springframework.context.annotation.Import;

/**
 * Test composition root of the BC-09 integration tests (Foundations §10.5): the kernel
 * infrastructure as the host imports it, {@code CvJobAnalysisModuleConfiguration} and the upstream
 * fakes, on the singleton {@link PostgresTestContainer}. There is no REST API configuration (§12).
 *
 * <p>This package does NOT enclose the module's packages: repositories, adapters, the three {@code
 * contracts.api} facades, the worker and the scheduler must be registered by {@code
 * CvJobAnalysisModuleConfiguration} itself, as under the host.
 */
@SpringBootConfiguration
@EnableAutoConfiguration
@ImportTestcontainers(PostgresTestContainer.class)
@Import({
  KernelInfrastructureConfiguration.class,
  CvJobAnalysisModuleConfiguration.class,
  UpstreamFakesConfiguration.class
})
public class CvJobAnalysisTestApplication {}
