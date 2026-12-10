package org.jobsite.employer.integration.support;

import org.jobsite.buildingblocks.infrastructure.KernelInfrastructureConfiguration;
import org.jobsite.buildingblocks.testing.PostgresTestContainer;
import org.jobsite.employer.api.EmployerApiConfiguration;
import org.jobsite.employer.infrastructure.config.EmployerModuleConfiguration;
import org.springframework.boot.SpringBootConfiguration;
import org.springframework.boot.autoconfigure.EnableAutoConfiguration;
import org.springframework.boot.testcontainers.context.ImportTestcontainers;
import org.springframework.context.annotation.Import;

/**
 * Test composition root of the BC-05 integration tests (Foundations §10.5): the kernel
 * infrastructure as the host imports it, {@code EmployerModuleConfiguration}, {@code
 * EmployerApiConfiguration} and the upstream fakes, on the singleton {@link PostgresTestContainer}.
 *
 * <p>This package does NOT enclose the module's packages: JPA entities, repositories, adapters and
 * the scheduled worker/reconciler beans must be registered by {@code EmployerModuleConfiguration}
 * itself, as under the host.
 */
@SpringBootConfiguration
@EnableAutoConfiguration
@ImportTestcontainers(PostgresTestContainer.class)
@Import({
  KernelInfrastructureConfiguration.class,
  EmployerModuleConfiguration.class,
  EmployerApiConfiguration.class,
  UpstreamFakesConfiguration.class
})
public class EmployerTestApplication {}
