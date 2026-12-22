package org.jobsite.partnerintegration.integration.support;

import org.jobsite.buildingblocks.infrastructure.KernelInfrastructureConfiguration;
import org.jobsite.buildingblocks.testing.PostgresTestContainer;
import org.jobsite.partnerintegration.api.PartnerIntegrationApiConfiguration;
import org.jobsite.partnerintegration.infrastructure.config.PartnerIntegrationModuleConfiguration;
import org.springframework.boot.SpringBootConfiguration;
import org.springframework.boot.autoconfigure.EnableAutoConfiguration;
import org.springframework.boot.testcontainers.context.ImportTestcontainers;
import org.springframework.context.annotation.Import;

/**
 * Test composition root of the BC-08 integration tests (Foundations §10.5): the kernel
 * infrastructure as the host imports it, {@code PartnerIntegrationModuleConfiguration}, {@code
 * PartnerIntegrationApiConfiguration} and the upstream fakes, on the singleton {@link
 * PostgresTestContainer}.
 *
 * <p>This package does NOT enclose the module's packages: repositories, adapters, the import worker
 * and its scheduler must be registered by {@code PartnerIntegrationModuleConfiguration} itself, as
 * under the host.
 */
@SpringBootConfiguration
@EnableAutoConfiguration
@ImportTestcontainers(PostgresTestContainer.class)
@Import({
  KernelInfrastructureConfiguration.class,
  PartnerIntegrationModuleConfiguration.class,
  PartnerIntegrationApiConfiguration.class,
  UpstreamFakesConfiguration.class
})
public class PartnerIntegrationTestApplication {}
