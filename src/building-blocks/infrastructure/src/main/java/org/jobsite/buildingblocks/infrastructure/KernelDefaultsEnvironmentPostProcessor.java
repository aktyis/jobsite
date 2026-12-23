package org.jobsite.buildingblocks.infrastructure;

import java.util.Map;
import org.springframework.boot.SpringApplication;
import org.springframework.boot.env.EnvironmentPostProcessor;
import org.springframework.core.env.ConfigurableEnvironment;
import org.springframework.core.env.MapPropertySource;

/**
 * Lowest-precedence defaults every application with the kernel needs (Foundations §7.2, §7.4):
 * Spring Boot's Flyway auto-configuration is off ({@link ModuleFlywayMigrator} migrates each schema
 * instead), so an integration test that forgets {@code spring.flyway.enabled=false} never migrates
 * module folders into the {@code public} schema.
 */
public final class KernelDefaultsEnvironmentPostProcessor implements EnvironmentPostProcessor {

  static final String SOURCE_NAME = "jobsite-kernel-defaults";

  @Override
  public void postProcessEnvironment(
      ConfigurableEnvironment environment, SpringApplication application) {
    if (!environment.getPropertySources().contains(SOURCE_NAME)) {
      environment
          .getPropertySources()
          .addLast(new MapPropertySource(SOURCE_NAME, Map.of("spring.flyway.enabled", "false")));
    }
  }
}
