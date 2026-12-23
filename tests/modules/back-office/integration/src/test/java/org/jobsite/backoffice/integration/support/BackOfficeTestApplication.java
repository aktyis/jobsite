package org.jobsite.backoffice.integration.support;

import org.jobsite.backoffice.api.BackOfficeApiConfiguration;
import org.jobsite.backoffice.infrastructure.config.BackOfficeModuleConfiguration;
import org.jobsite.buildingblocks.infrastructure.KernelInfrastructureConfiguration;
import org.jobsite.buildingblocks.testing.PostgresTestContainer;
import org.springframework.boot.SpringBootConfiguration;
import org.springframework.boot.autoconfigure.EnableAutoConfiguration;
import org.springframework.boot.testcontainers.context.ImportTestcontainers;
import org.springframework.context.annotation.Import;

/**
 * Test composition root of the BC-14 integration tests (Foundations 10.5): the kernel
 * infrastructure as the host imports it, {@code BackOfficeModuleConfiguration}, {@code
 * BackOfficeApiConfiguration}, fakes of the owner {@code contracts.api} interfaces and the fixture
 * owner module of T-BC14-I10, on the singleton {@link PostgresTestContainer}.
 *
 * <p>This package does NOT enclose the module's packages: repositories, adapters, subscribers, the
 * retrier, the monitor, the schedulers, the facade and the controllers must be registered by the
 * two module configurations themselves, as under the host.
 */
@SpringBootConfiguration
@EnableAutoConfiguration
@ImportTestcontainers(PostgresTestContainer.class)
@Import({
  KernelInfrastructureConfiguration.class,
  BackOfficeModuleConfiguration.class,
  BackOfficeApiConfiguration.class,
  UpstreamFakesConfiguration.class,
  FixtureOwnerModule.class
})
public class BackOfficeTestApplication {}
