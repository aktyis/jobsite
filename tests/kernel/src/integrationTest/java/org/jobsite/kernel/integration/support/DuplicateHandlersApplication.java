package org.jobsite.kernel.integration.support;

import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import org.jobsite.buildingblocks.application.HandlerSet;
import org.jobsite.buildingblocks.domain.Result;
import org.jobsite.buildingblocks.infrastructure.KernelInfrastructureConfiguration;
import org.jobsite.buildingblocks.infrastructure.ModuleDescriptor;
import org.jobsite.kernel.integration.support.FixtureMessages.BetaCreateItem;
import org.jobsite.kernel.integration.support.FixtureMessages.BetaItemExists;
import org.springframework.boot.SpringBootConfiguration;
import org.springframework.boot.autoconfigure.EnableAutoConfiguration;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.boot.autoconfigure.jdbc.JdbcConnectionDetails;
import org.springframework.boot.builder.SpringApplicationBuilder;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;
import org.springframework.jdbc.core.simple.JdbcClient;

/**
 * K-40 negative composition. Two complete modules (kernel-beta, kernel-gamma, each with a {@link
 * ModuleDescriptor}) register a handler for the same command type ({@code
 * kernel-fixture.duplicate=true}) or the same query type ({@code
 * kernel-fixture.duplicate-query=true}). Starting must fail with IllegalStateException. With both
 * properties false the application must start (control run: the failure comes from the duplicate,
 * not from the wiring).
 *
 * <p>Runs on its own database {@value #DATABASE} in the same container, so its relay and inbox
 * processor never touch the main test context's fixture schemas.
 */
@SpringBootConfiguration
@EnableAutoConfiguration
@Import(KernelInfrastructureConfiguration.class)
public class DuplicateHandlersApplication {

  public static final String DATABASE = "kernel_duplicate";

  private static final Pattern DB_IN_URL =
      Pattern.compile("^(jdbc:postgresql://[^/]+/)([^?]*)(.*)$");

  /**
   * Builder for this application on database {@value #DATABASE} (created on first use), with the
   * given duplicate switches.
   */
  public static SpringApplicationBuilder builder(
      JdbcConnectionDetails main,
      JdbcClient mainJdbc,
      boolean duplicateCommand,
      boolean duplicateQuery) {
    Integer exists =
        mainJdbc
            .sql("SELECT count(*) FROM pg_database WHERE datname = :d")
            .param("d", DATABASE)
            .query(Integer.class)
            .single();
    if (exists == 0) {
      mainJdbc.sql("CREATE DATABASE " + DATABASE).update();
    }
    Matcher m = DB_IN_URL.matcher(main.getJdbcUrl());
    if (!m.matches()) {
      throw new IllegalStateException("unexpected JDBC URL " + main.getJdbcUrl());
    }
    return new SpringApplicationBuilder(DuplicateHandlersApplication.class)
        .profiles("local", "it")
        .properties(
            "spring.datasource.url=" + m.group(1) + DATABASE + m.group(3),
            "spring.datasource.username=" + main.getUsername(),
            "spring.datasource.password=" + main.getPassword(),
            "spring.flyway.enabled=false",
            "jobsite.security.mode=stub",
            "server.port=0",
            "kernel-fixture.duplicate=" + duplicateCommand,
            "kernel-fixture.duplicate-query=" + duplicateQuery);
  }

  @Bean
  ModuleDescriptor duplicateBetaModule() {
    return new ModuleDescriptor(FixtureModules.BETA, "classpath:db/migration/kernel_beta");
  }

  @Bean
  ModuleDescriptor duplicateGammaModule() {
    return new ModuleDescriptor(FixtureModules.GAMMA, "classpath:db/migration/kernel_gamma");
  }

  @Bean
  HandlerSet firstDuplicate() {
    return new HandlerSet(
        FixtureModules.BETA,
        List.of(AlphaHandlers.handler(BetaCreateItem.class, c -> Result.success(c.itemId()))),
        List.of(BetaHandlers.query(BetaItemExists.class, q -> Result.success(true))),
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

  @Bean
  @ConditionalOnProperty(name = "kernel-fixture.duplicate-query", havingValue = "true")
  HandlerSet secondDuplicateQuery() {
    return new HandlerSet(
        FixtureModules.GAMMA,
        List.of(),
        List.of(BetaHandlers.query(BetaItemExists.class, q -> Result.success(false))),
        List.of());
  }

  /** True if any throwable in the cause chain is an IllegalStateException. */
  public static boolean causedByIllegalState(Throwable thrown) {
    for (Throwable t = thrown; t != null; t = t.getCause()) {
      if (t instanceof IllegalStateException) {
        return true;
      }
    }
    return false;
  }
}
