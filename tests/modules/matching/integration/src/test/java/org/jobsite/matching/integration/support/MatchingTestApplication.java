package org.jobsite.matching.integration.support;

import org.jobsite.buildingblocks.infrastructure.KernelInfrastructureConfiguration;
import org.jobsite.buildingblocks.testing.PostgresTestContainer;
import org.jobsite.matching.api.MatchingApiConfiguration;
import org.jobsite.matching.infrastructure.config.MatchingModuleConfiguration;
import org.springframework.boot.SpringBootConfiguration;
import org.springframework.boot.autoconfigure.EnableAutoConfiguration;
import org.springframework.boot.testcontainers.context.ImportTestcontainers;
import org.springframework.context.annotation.Import;

/**
 * Test composition root of the BC-11 integration tests (Foundations §10.5): the kernel
 * infrastructure as the host imports it, {@code MatchingModuleConfiguration}, {@code
 * MatchingApiConfiguration} and fakes of the upstream BC-02 / BC-05 / BC-09 {@code contracts.api}
 * (slice plan rule 18), on the singleton {@link PostgresTestContainer}.
 *
 * <p>This package does NOT enclose the module's packages: repositories, adapters, subscribers, the
 * worker, the weekly runner and the facades must be registered by the two module configurations
 * themselves, as under the host.
 */
@SpringBootConfiguration
@EnableAutoConfiguration
@ImportTestcontainers(PostgresTestContainer.class)
@Import({
  KernelInfrastructureConfiguration.class,
  MatchingModuleConfiguration.class,
  MatchingApiConfiguration.class,
  UpstreamFakesConfiguration.class
})
public class MatchingTestApplication {}
