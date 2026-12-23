package org.jobsite.jobdiscovery.integration.support;

import org.jobsite.buildingblocks.infrastructure.KernelInfrastructureConfiguration;
import org.jobsite.buildingblocks.testing.OpenSearchTestContainer;
import org.jobsite.buildingblocks.testing.PostgresTestContainer;
import org.jobsite.jobdiscovery.api.JobDiscoveryApiConfiguration;
import org.jobsite.jobdiscovery.infrastructure.config.JobDiscoveryModuleConfiguration;
import org.springframework.boot.SpringBootConfiguration;
import org.springframework.boot.autoconfigure.EnableAutoConfiguration;
import org.springframework.boot.testcontainers.context.ImportTestcontainers;
import org.springframework.context.annotation.Import;

/**
 * Test composition root of the BC-12 integration tests (Foundations §10.5): the kernel
 * infrastructure as the host imports it, {@code JobDiscoveryModuleConfiguration}, {@code
 * JobDiscoveryApiConfiguration} and fakes of the seven upstream {@code contracts.api} interfaces
 * (trace TS-17), on the singleton PostgreSQL and OpenSearch containers.
 *
 * <p>This package does NOT enclose the module's packages: repositories, adapters, subscribers, the
 * index initializer and the controllers must be registered by the two module configurations
 * themselves, as under the host.
 */
@SpringBootConfiguration
@EnableAutoConfiguration
@ImportTestcontainers({PostgresTestContainer.class, OpenSearchTestContainer.class})
@Import({
  KernelInfrastructureConfiguration.class,
  JobDiscoveryModuleConfiguration.class,
  JobDiscoveryApiConfiguration.class,
  UpstreamFakesConfiguration.class
})
public class JobDiscoveryTestApplication {}
