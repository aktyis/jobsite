package org.jobsite.documentlanguage.integration.support;

import org.jobsite.buildingblocks.infrastructure.KernelInfrastructureConfiguration;
import org.jobsite.buildingblocks.testing.PostgresTestContainer;
import org.jobsite.documentlanguage.api.DocumentLanguageApiConfiguration;
import org.jobsite.documentlanguage.infrastructure.config.DocumentLanguageModuleConfiguration;
import org.springframework.boot.SpringBootConfiguration;
import org.springframework.boot.autoconfigure.EnableAutoConfiguration;
import org.springframework.boot.testcontainers.context.ImportTestcontainers;
import org.springframework.context.annotation.Import;

/**
 * Test composition root of the BC-03 integration tests (Foundations §10.5): the kernel
 * infrastructure as the host imports it, {@code DocumentLanguageModuleConfiguration} and {@code
 * DocumentLanguageApiConfiguration} on the singleton {@link PostgresTestContainer}. DLS calls no
 * other module, so no upstream stub is needed (plan S1).
 *
 * <p>This package does NOT enclose the module's infrastructure packages: JPA entities and
 * repositories must be registered by {@code DocumentLanguageModuleConfiguration} itself, as under
 * the host.
 */
@SpringBootConfiguration
@EnableAutoConfiguration
@ImportTestcontainers(PostgresTestContainer.class)
@Import({
  KernelInfrastructureConfiguration.class,
  DocumentLanguageModuleConfiguration.class,
  DocumentLanguageApiConfiguration.class
})
public class DocumentLanguageTestApplication {}
