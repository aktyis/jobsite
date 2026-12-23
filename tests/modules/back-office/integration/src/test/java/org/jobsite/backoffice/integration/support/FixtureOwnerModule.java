package org.jobsite.backoffice.integration.support;

import java.util.List;
import java.util.UUID;
import org.jobsite.buildingblocks.application.Command;
import org.jobsite.buildingblocks.application.CommandHandler;
import org.jobsite.buildingblocks.application.HandlerSet;
import org.jobsite.buildingblocks.application.ModuleId;
import org.jobsite.buildingblocks.domain.Error;
import org.jobsite.buildingblocks.domain.Result;
import org.jobsite.buildingblocks.infrastructure.ModuleDescriptor;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.jdbc.core.simple.JdbcClient;

/**
 * Test owner module for T-BC14-I10 (package 13.3, K-47). No kernel helper for a fixture owner
 * module exists for module tests (the kernel's {@code FixtureModules} lives in {@code tests/kernel}
 * only), so this module is built here from the same public kernel types a real module uses: a
 * {@link ModuleDescriptor} (Flyway location {@code classpath:db/migration/bo_fixture_owner}, schema
 * {@code bo_fixture_owner}) and a {@link HandlerSet} with one command handler.
 *
 * <p>{@link FixtureOwnerCommit} inserts one row into the owner's own schema and returns a Failure
 * (variant 1: the owner's transaction rolls the row back) or a Success (variant 2: the row stays
 * committed in the owner's own transaction).
 */
@TestConfiguration(proxyBeanMethods = false)
public class FixtureOwnerModule {

  public static final ModuleId MODULE = new ModuleId("bo-fixture-owner");
  public static final String REJECTED_CODE = "BO_FIXTURE_OWNER_REJECTED";

  /** The command; {@code fail} selects variant 1 (Failure) or 2 (Success). */
  public record FixtureOwnerCommit(UUID itemId, boolean fail) implements Command<UUID> {}

  @Bean
  ModuleDescriptor boFixtureOwnerModule() {
    return new ModuleDescriptor(MODULE, "classpath:db/migration/bo_fixture_owner");
  }

  @Bean
  HandlerSet boFixtureOwnerHandlers(JdbcClient jdbc) {
    CommandHandler<FixtureOwnerCommit, UUID> commit =
        new CommandHandler<>() {
          @Override
          public Class<FixtureOwnerCommit> commandType() {
            return FixtureOwnerCommit.class;
          }

          @Override
          public Result<UUID> handle(FixtureOwnerCommit command) {
            jdbc.sql("INSERT INTO bo_fixture_owner.item (id, label) VALUES (:id, 'owner')")
                .param("id", command.itemId())
                .update();
            return command.fail()
                ? Result.failure(Error.invalidState(REJECTED_CODE, "The fixture owner rejects."))
                : Result.success(command.itemId());
          }
        };
    return new HandlerSet(MODULE, List.of(commit), List.of(), List.of());
  }
}
