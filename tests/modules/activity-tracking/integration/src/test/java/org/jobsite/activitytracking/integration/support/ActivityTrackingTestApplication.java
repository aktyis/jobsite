package org.jobsite.activitytracking.integration.support;

import org.jobsite.activitytracking.api.ActivityTrackingApiConfiguration;
import org.jobsite.activitytracking.infrastructure.config.ActivityTrackingModuleConfiguration;
import org.jobsite.buildingblocks.infrastructure.KernelInfrastructureConfiguration;
import org.jobsite.buildingblocks.testing.PostgresTestContainer;
import org.springframework.boot.SpringBootConfiguration;
import org.springframework.boot.autoconfigure.EnableAutoConfiguration;
import org.springframework.boot.testcontainers.context.ImportTestcontainers;
import org.springframework.context.annotation.Import;

/**
 * Test composition root of the BC-10 integration tests (Foundations §10.5): the kernel
 * infrastructure as the host imports it, {@code ActivityTrackingModuleConfiguration} and {@code
 * ActivityTrackingApiConfiguration}, on the singleton {@link PostgresTestContainer}. BC-10 makes no
 * synchronous call to another module, so there are no upstream fakes (slice plan rule 13).
 *
 * <p>This package does NOT enclose the module's packages: repositories, subscribers, the retention
 * process, the scheduler and the partition maintainer must be registered by {@code
 * ActivityTrackingModuleConfiguration} itself, as under the host.
 */
@SpringBootConfiguration
@EnableAutoConfiguration
@ImportTestcontainers(PostgresTestContainer.class)
@Import({
  KernelInfrastructureConfiguration.class,
  ActivityTrackingModuleConfiguration.class,
  ActivityTrackingApiConfiguration.class,
  TestClockConfiguration.class
})
public class ActivityTrackingTestApplication {}
