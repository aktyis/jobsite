package org.jobsite.taxonomy.infratest;

import org.jobsite.buildingblocks.infrastructure.KernelInfrastructureConfiguration;
import org.jobsite.buildingblocks.testing.PostgresTestContainer;
import org.jobsite.taxonomy.api.TaxonomyApiConfiguration;
import org.jobsite.taxonomy.infrastructure.config.TaxonomyModuleConfiguration;
import org.springframework.boot.SpringBootConfiguration;
import org.springframework.boot.autoconfigure.EnableAutoConfiguration;
import org.springframework.boot.testcontainers.context.ImportTestcontainers;
import org.springframework.context.annotation.Import;

/** Composition root of the builder-owned BC-02 persistence ITs (as the host wires the module). */
@SpringBootConfiguration
@EnableAutoConfiguration
@ImportTestcontainers(PostgresTestContainer.class)
@Import({
  KernelInfrastructureConfiguration.class,
  TaxonomyModuleConfiguration.class,
  TaxonomyApiConfiguration.class
})
public class InfraTestApplication {}
