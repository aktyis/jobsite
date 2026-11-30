package org.jobsite.kernel.integration.support;

import java.util.List;
import org.jobsite.buildingblocks.application.HandlerSet;
import org.jobsite.buildingblocks.domain.Result;
import org.jobsite.buildingblocks.infrastructure.KernelInfrastructureConfiguration;
import org.jobsite.kernel.integration.support.FixtureMessages.BetaCreateItem;
import org.springframework.boot.SpringBootConfiguration;
import org.springframework.boot.autoconfigure.EnableAutoConfiguration;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;

/**
 * K-40 negative composition: two HandlerSets (two modules) register a handler for the same command
 * type. Starting this application must fail with IllegalStateException. With {@code
 * kernel-fixture.duplicate=false} the second HandlerSet is absent and the application must start
 * (control run, proves the failure comes from the duplicate and not from the wiring).
 */
@SpringBootConfiguration
@EnableAutoConfiguration
@Import(KernelInfrastructureConfiguration.class)
public class DuplicateHandlersApplication {

  @Bean
  HandlerSet firstDuplicate() {
    return new HandlerSet(
        FixtureModules.BETA,
        List.of(AlphaHandlers.handler(BetaCreateItem.class, c -> Result.success(c.itemId()))),
        List.of(),
        List.of());
  }

  @Bean
  @ConditionalOnProperty(name = "kernel-fixture.duplicate", havingValue = "true")
  HandlerSet secondDuplicate() {
    return new HandlerSet(
        FixtureModules.GAMMA,
        List.of(AlphaHandlers.handler(BetaCreateItem.class, c -> Result.success(c.itemId()))),
        List.of(),
        List.of());
  }
}
