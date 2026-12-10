package org.jobsite.content.integration.support;

import org.jobsite.buildingblocks.infrastructure.KernelInfrastructureConfiguration;
import org.jobsite.buildingblocks.testing.PostgresTestContainer;
import org.jobsite.content.api.ContentApiConfiguration;
import org.jobsite.content.infrastructure.config.ContentModuleConfiguration;
import org.springframework.boot.SpringBootConfiguration;
import org.springframework.boot.autoconfigure.EnableAutoConfiguration;
import org.springframework.boot.testcontainers.context.ImportTestcontainers;
import org.springframework.context.annotation.Import;

/**
 * Test composition root of the BC-06 integration tests (Foundations §10.5): the kernel
 * infrastructure as the host imports it, {@code ContentModuleConfiguration} and {@code
 * ContentApiConfiguration} on the singleton {@link PostgresTestContainer}. BC-06 calls no other
 * module (package §9.2), so no upstream stub is needed; the external CMS is a WireMock server.
 *
 * <p>This package does NOT enclose the module's infrastructure packages: JPA entities and
 * repositories must be registered by {@code ContentModuleConfiguration} itself, as under the host.
 */
@SpringBootConfiguration
@EnableAutoConfiguration
@ImportTestcontainers(PostgresTestContainer.class)
@Import({
  KernelInfrastructureConfiguration.class,
  ContentModuleConfiguration.class,
  ContentApiConfiguration.class
})
public class ContentTestApplication {}
