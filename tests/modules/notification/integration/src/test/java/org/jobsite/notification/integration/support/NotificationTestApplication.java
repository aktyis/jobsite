package org.jobsite.notification.integration.support;

import org.jobsite.buildingblocks.infrastructure.KernelInfrastructureConfiguration;
import org.jobsite.buildingblocks.testing.PostgresTestContainer;
import org.jobsite.notification.api.NotificationApiConfiguration;
import org.jobsite.notification.infrastructure.config.NotificationModuleConfiguration;
import org.springframework.boot.SpringBootConfiguration;
import org.springframework.boot.autoconfigure.EnableAutoConfiguration;
import org.springframework.boot.testcontainers.context.ImportTestcontainers;
import org.springframework.context.annotation.Import;

/**
 * Test composition root of the BC-15 integration tests (Foundations §10.5): the kernel
 * infrastructure as the host imports it, {@code NotificationModuleConfiguration}, {@code
 * NotificationApiConfiguration} and the fakes of the upstream contracts, on the singleton {@link
 * PostgresTestContainer}.
 *
 * <p>This package does NOT enclose the module's packages: repositories, adapters, subscribers, the
 * workers, the SSE stream and the controllers must be registered by the two module configurations
 * themselves, as under the host.
 */
@SpringBootConfiguration
@EnableAutoConfiguration
@ImportTestcontainers(PostgresTestContainer.class)
@Import({
  KernelInfrastructureConfiguration.class,
  NotificationModuleConfiguration.class,
  NotificationApiConfiguration.class,
  UpstreamFakesConfiguration.class
})
public class NotificationTestApplication {}
