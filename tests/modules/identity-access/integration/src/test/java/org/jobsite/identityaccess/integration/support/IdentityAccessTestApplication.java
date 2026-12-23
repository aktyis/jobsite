package org.jobsite.identityaccess.integration.support;

import org.jobsite.buildingblocks.infrastructure.KernelInfrastructureConfiguration;
import org.jobsite.buildingblocks.testing.PostgresTestContainer;
import org.jobsite.identityaccess.api.IdentityAccessApiConfiguration;
import org.jobsite.identityaccess.infrastructure.config.IdentityAccessModuleConfiguration;
import org.springframework.boot.SpringBootConfiguration;
import org.springframework.boot.autoconfigure.EnableAutoConfiguration;
import org.springframework.boot.testcontainers.context.ImportTestcontainers;
import org.springframework.context.annotation.Import;

/**
 * Test composition root of the BC-01 integration tests (Foundations §10.5): the kernel
 * infrastructure exactly as the host imports it, {@code IdentityAccessModuleConfiguration}, {@code
 * IdentityAccessApiConfiguration}, the test port overrides ({@link TestPortsConfiguration}) and a
 * probe controller ({@link ActorProbeController}), on the singleton {@link PostgresTestContainer}.
 *
 * <p>This package does NOT enclose the module's packages: JPA entities and repositories must be
 * registered by {@code IdentityAccessModuleConfiguration} itself, as under the host.
 */
@SpringBootConfiguration
@EnableAutoConfiguration
@ImportTestcontainers(PostgresTestContainer.class)
@Import({
  KernelInfrastructureConfiguration.class,
  IdentityAccessModuleConfiguration.class,
  IdentityAccessApiConfiguration.class,
  TestPortsConfiguration.class,
  ActorProbeController.class
})
public class IdentityAccessTestApplication {}
