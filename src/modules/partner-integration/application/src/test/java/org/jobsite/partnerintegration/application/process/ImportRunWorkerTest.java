package org.jobsite.partnerintegration.application.process;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.jobsite.buildingblocks.application.Command;
import org.jobsite.buildingblocks.application.CommandBus;
import org.jobsite.buildingblocks.application.MessageContext;
import org.jobsite.buildingblocks.domain.Result;
import org.jobsite.buildingblocks.sharedkernel.PartnerId;
import org.jobsite.partnerintegration.application.command.ClaimImportRunCommand;
import org.jobsite.partnerintegration.application.command.FailImportRunCommand;
import org.jobsite.partnerintegration.domain.model.ClaimedImportRun;
import org.junit.jupiter.api.Test;

class ImportRunWorkerTest {

  private static final ClaimedImportRun RUN =
      new ClaimedImportRun(
          UUID.randomUUID(),
          new PartnerId(UUID.randomUUID()),
          "jobs.csv",
          new byte[] {1},
          false,
          false);

  private final List<Command<?>> sent = new ArrayList<>();

  private final CommandBus bus =
      new CommandBus() {
        @Override
        @SuppressWarnings("unchecked")
        public <R> Result<R> send(Command<R> command, MessageContext context) {
          sent.add(command);
          if (command instanceof ClaimImportRunCommand) {
            return (Result<R>)
                Result.success(sent.size() == 1 ? Optional.of(RUN) : Optional.empty());
          }
          return (Result<R>) Result.success(null);
        }

        @Override
        public <R> Result<R> send(Command<R> command) {
          throw new IllegalStateException("system context expected");
        }
      };

  @Test
  void anUnexpectedFeedFaultEndsTheRunFailed() {
    ImportRunWorker worker =
        new ImportRunWorker(
            bus,
            source -> {
              throw new IllegalStateException("parser fault");
            },
            UUID::randomUUID);

    assertThat(worker.processNext()).isTrue();

    assertThat(sent.get(sent.size() - 1)).isEqualTo(new FailImportRunCommand(RUN.id()));
    assertThat(worker.processNext()).isFalse();
  }
}
