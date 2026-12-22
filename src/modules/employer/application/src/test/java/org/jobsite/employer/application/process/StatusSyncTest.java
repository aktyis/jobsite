package org.jobsite.employer.application.process;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.UUID;
import java.util.function.Function;
import org.jobsite.buildingblocks.application.Command;
import org.jobsite.buildingblocks.application.CommandBus;
import org.jobsite.buildingblocks.application.MessageContext;
import org.jobsite.buildingblocks.domain.Error;
import org.jobsite.buildingblocks.domain.Result;
import org.jobsite.buildingblocks.sharedkernel.EmployerId;
import org.jobsite.employer.application.command.SyncEmployerVerificationStatusCommand;
import org.junit.jupiter.api.Test;

/** Review S8 / S-3: a failed best-effort sync is logged (id and code only), never thrown. */
class StatusSyncTest {

  private final EmployerId id = new EmployerId(UUID.randomUUID());
  private final VerificationStatusReconcilerTest.RecordingLogger log =
      new VerificationStatusReconcilerTest.RecordingLogger();

  private static CommandBus bus(Function<Command<?>, Result<?>> reply) {
    return new CommandBus() {
      @Override
      @SuppressWarnings("unchecked")
      public <R> Result<R> send(Command<R> command) {
        assertThat(command).isInstanceOf(SyncEmployerVerificationStatusCommand.class);
        return (Result<R>) reply.apply(command);
      }

      @Override
      public <R> Result<R> send(Command<R> command, MessageContext context) {
        return send(command);
      }
    };
  }

  @Test
  void aSuccessfulSyncLogsNothing() {
    StatusSync.bestEffort(bus(c -> Result.success()), id, log);

    assertThat(log.lines).isEmpty();
  }

  @Test
  void aFailureResultIsLoggedWithItsCode() {
    StatusSync.bestEffort(
        bus(c -> Result.failure(Error.conflict("EMPLOYER_CONCURRENT_UPDATE", "clash"))), id, log);

    assertThat(log.infos())
        .singleElement()
        .asString()
        .contains(id.value().toString())
        .contains("EMPLOYER_CONCURRENT_UPDATE");
  }

  @Test
  void anExceptionIsLoggedWithItsClassAndSwallowed() {
    StatusSync.bestEffort(
        bus(c -> {
          throw new IllegalStateException("secret detail o@acme.test");
        }),
        id,
        log);

    assertThat(log.infos())
        .singleElement()
        .asString()
        .contains(id.value().toString())
        .contains("java.lang.IllegalStateException")
        .doesNotContain("o@acme.test");
  }
}
