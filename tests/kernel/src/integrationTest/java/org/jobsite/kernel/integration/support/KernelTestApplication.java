package org.jobsite.kernel.integration.support;

import org.jobsite.buildingblocks.infrastructure.KernelInfrastructureConfiguration;
import org.jobsite.buildingblocks.testing.PostgresTestContainer;
import org.springframework.boot.SpringBootConfiguration;
import org.springframework.boot.autoconfigure.EnableAutoConfiguration;
import org.springframework.boot.testcontainers.context.ImportTestcontainers;
import org.springframework.context.annotation.Import;

/**
 * Test composition root for the kernel integration tests: the kernel infrastructure exactly as the
 * host imports it (Foundations §5.8), the three fixture modules and the two test controllers (K-44,
 * K-70 … K-73), on the singleton {@code PostgresTestContainer} with {@code @ServiceConnection}
 * (§5.9).
 */
@SpringBootConfiguration
@EnableAutoConfiguration
@ImportTestcontainers(PostgresTestContainer.class)
@Import({
  KernelInfrastructureConfiguration.class,
  FixtureModules.class,
  KernelSampleController.class,
  KernelProblemController.class
})
public class KernelTestApplication {}
