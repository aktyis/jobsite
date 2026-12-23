package org.jobsite.applicationtracking.integration.support;

import org.jobsite.applicationtracking.api.ApplicationTrackingApiConfiguration;
import org.jobsite.applicationtracking.infrastructure.config.ApplicationTrackingModuleConfiguration;
import org.jobsite.buildingblocks.infrastructure.KernelInfrastructureConfiguration;
import org.jobsite.buildingblocks.testing.PostgresTestContainer;
import org.springframework.boot.SpringBootConfiguration;
import org.springframework.boot.autoconfigure.EnableAutoConfiguration;
import org.springframework.boot.testcontainers.context.ImportTestcontainers;
import org.springframework.context.annotation.Import;

/**
 * Test composition root of the BC-13 integration tests (Foundations §10.5): the kernel
 * infrastructure as the host imports it, {@code ApplicationTrackingModuleConfiguration}, {@code
 * ApplicationTrackingApiConfiguration} and fakes of the upstream BC-03 / BC-04 / BC-05 / BC-07
 * {@code contracts.api} (slice plan rule 16), on the singleton {@link PostgresTestContainer}.
 *
 * <p>This package does NOT enclose the module's packages: repositories, adapters, subscribers, the
 * worker, the facade and the controllers must be registered by the two module configurations
 * themselves, as under the host.
 */
@SpringBootConfiguration
@EnableAutoConfiguration
@ImportTestcontainers(PostgresTestContainer.class)
@Import({
  KernelInfrastructureConfiguration.class,
  ApplicationTrackingModuleConfiguration.class,
  ApplicationTrackingApiConfiguration.class,
  UpstreamFakesConfiguration.class
})
public class ApplicationTrackingTestApplication {}
