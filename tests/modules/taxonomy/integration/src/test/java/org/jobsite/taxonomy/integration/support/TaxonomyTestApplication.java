package org.jobsite.taxonomy.integration.support;

import org.jobsite.buildingblocks.infrastructure.KernelInfrastructureConfiguration;
import org.jobsite.buildingblocks.testing.PostgresTestContainer;
import org.jobsite.taxonomy.api.TaxonomyApiConfiguration;
import org.jobsite.taxonomy.infrastructure.config.TaxonomyModuleConfiguration;
import org.springframework.boot.SpringBootConfiguration;
import org.springframework.boot.autoconfigure.EnableAutoConfiguration;
import org.springframework.boot.testcontainers.context.ImportTestcontainers;
import org.springframework.context.annotation.Import;

/**
 * Test composition root of the BC-02 integration tests (Foundations §10.5): the kernel
 * infrastructure exactly as the host imports it, {@code TaxonomyModuleConfiguration}, {@code
 * TaxonomyApiConfiguration} and a test-only consumer module of #36 ({@link ProbeConsumerModule}),
 * on the singleton {@link PostgresTestContainer}.
 *
 * <p>This class lives in {@code org.jobsite.taxonomy.integration.support}, which does NOT enclose
 * the module's infrastructure packages: JPA entities and repositories must be registered by {@code
 * TaxonomyModuleConfiguration} itself, as they must be under the host ({@code org.jobsite.host}).
 */
@SpringBootConfiguration
@EnableAutoConfiguration
@ImportTestcontainers(PostgresTestContainer.class)
@Import({
  KernelInfrastructureConfiguration.class,
  TaxonomyModuleConfiguration.class,
  TaxonomyApiConfiguration.class,
  ProbeConsumerModule.class
})
public class TaxonomyTestApplication {}
